package handlers

import (
	"context"
	"encoding/json"
	"log/slog"
	"net/http"
	"sync"
	"time"

	"github.com/schoolapp/backend-go/internal/database"
	"github.com/schoolapp/backend-go/internal/models"
	"github.com/schoolapp/backend-go/internal/storage"
)

// CleanupReport summarizes rows removed from Cloud SQL and objects deleted from Cloud Storage.
type CleanupReport struct {
	ExpiredNoticesDeleted     int `json:"expired_notices_deleted"`
	NoticeMediaDeleted        int `json:"notice_media_deleted"`
	OldHomeworkDeleted        int `json:"old_homework_deleted"`
	HomeworkMediaDeleted      int `json:"homework_media_deleted"`
	OldSubstitutionsDeleted   int `json:"old_substitutions_deleted"`
	OldAbsenceNotesDeleted    int `json:"old_absence_notes_deleted"`
	OldResolvedLeavesDeleted  int `json:"old_resolved_leaves_deleted"`
	PastHolidaysDeleted       int `json:"past_holidays_deleted"`
}

// CleanupService handles automatic expiration and storage garbage collection so temporary
// one-time data never piles up in Cloud SQL or Cloud Storage (GCS / R2).
type CleanupService struct {
	db    *database.DB
	store storage.ObjectStore

	mu             sync.Mutex
	lastNoticeSweep time.Time
}

func NewCleanupService(db *database.DB, store storage.ObjectStore) *CleanupService {
	return &CleanupService{db: db, store: store}
}

// DeleteMediaURLs deletes all Cloud Storage objects referenced by the supplied URLs or object keys.
func (c *CleanupService) DeleteMediaURLs(ctx context.Context, rawURLs ...string) int {
	if c == nil || c.store == nil || len(rawURLs) == 0 {
		return 0
	}
	seen := make(map[string]struct{}, len(rawURLs))
	deleted := 0
	for _, raw := range rawURLs {
		key := storage.ExtractObjectKey(raw)
		if key == "" {
			continue
		}
		if _, dup := seen[key]; dup {
			continue
		}
		seen[key] = struct{}{}
		if err := c.store.DeleteObject(ctx, key); err != nil {
			slog.Warn("cloud storage delete failed", "key", key, "error", err)
		} else {
			deleted++
		}
	}
	return deleted
}

func extractJSONURLList(raw []byte) []string {
	if len(raw) == 0 {
		return nil
	}
	var list []string
	if err := json.Unmarshal(raw, &list); err == nil {
		return list
	}
	return nil
}

// PurgeExpiredNoticesIfDue throttles inline read-triggered purges to at most once every 30 seconds
// while guaranteeing expired notices are still removed promptly on Cloud Run cold starts.
func (c *CleanupService) PurgeExpiredNoticesIfDue(ctx context.Context) {
	if c == nil || c.db == nil || c.db.Pool == nil {
		return
	}
	c.mu.Lock()
	if time.Since(c.lastNoticeSweep) < 30*time.Second {
		c.mu.Unlock()
		return
	}
	c.lastNoticeSweep = time.Now()
	c.mu.Unlock()

	_, _ = c.PurgeExpiredNotices(ctx)
}

// PurgeExpiredNotices permanently deletes every expired notice from Cloud SQL (`posts`)
// and removes its banner image and attachments from Cloud Storage (GCS / R2).
func (c *CleanupService) PurgeExpiredNotices(ctx context.Context) (deletedRows int, deletedFiles int) {
	if c == nil || c.db == nil || c.db.Pool == nil {
		return 0, 0
	}
	purgeCtx, cancel := context.WithTimeout(ctx, 15*time.Second)
	defer cancel()

	rows, err := c.db.Pool.Query(purgeCtx, `
		DELETE FROM posts
		WHERE (expires_at IS NOT NULL AND expires_at <= NOW())
		   OR (expires_at IS NULL AND created_at <= NOW() - INTERVAL '24 hours')
		RETURNING COALESCE(image_url, ''), COALESCE(attachments, '[]'::jsonb)
	`)
	if err != nil {
		slog.Warn("failed to purge expired notices", "error", err)
		return 0, 0
	}
	defer rows.Close()

	var mediaURLs []string
	for rows.Next() {
		var imgURL string
		var attachmentsRaw []byte
		if scanErr := rows.Scan(&imgURL, &attachmentsRaw); scanErr == nil {
			deletedRows++
			if imgURL != "" {
				mediaURLs = append(mediaURLs, imgURL)
			}
			mediaURLs = append(mediaURLs, extractJSONURLList(attachmentsRaw)...)
		}
	}

	if len(mediaURLs) > 0 {
		deletedFiles = c.DeleteMediaURLs(purgeCtx, mediaURLs...)
	}

	if deletedRows > 0 {
		slog.Info("purged expired notices from Cloud SQL and Cloud Storage",
			"deleted_notices", deletedRows,
			"deleted_media_files", deletedFiles,
		)
	}
	return deletedRows, deletedFiles
}

// RunFullRetentionCleanup removes expired notices plus old one-time operational data
// (old homework & attachments >30d, daily substitutions >14d, reviewed absence notes >60d,
// resolved leave requests >90d, and past holidays >60d) while preserving all permanent
// academic records (users, exam marks, attendance, study notes, referrals).
func (c *CleanupService) RunFullRetentionCleanup(ctx context.Context) CleanupReport {
	var report CleanupReport
	if c == nil || c.db == nil || c.db.Pool == nil {
		return report
	}

	cleanupCtx, cancel := context.WithTimeout(ctx, 45*time.Second)
	defer cancel()

	// 1. Expired Latest Notices + their Cloud Storage images/attachments
	report.ExpiredNoticesDeleted, report.NoticeMediaDeleted = c.PurgeExpiredNotices(cleanupCtx)

	// 1b. Expired Classroom Doubts (4-day sliding TTL with no replies/interactions) + their Cloud Storage images
	if discRows, err := c.db.Pool.Query(cleanupCtx, `
		DELETE FROM discussions
		WHERE expires_at IS NOT NULL AND expires_at <= NOW()
		RETURNING COALESCE(image_url, '')
	`); err == nil {
		var discMedia []string
		for discRows.Next() {
			var img string
			if discRows.Scan(&img) == nil && img != "" {
				discMedia = append(discMedia, img)
			}
		}
		discRows.Close()
		if len(discMedia) > 0 {
			c.DeleteMediaURLs(cleanupCtx, discMedia...)
		}
	}

	// 2. Old one-time daily homework (> 30 days) + their Cloud Storage attachments
	if hwRows, err := c.db.Pool.Query(cleanupCtx, `
		DELETE FROM homework_assignments
		WHERE created_at < NOW() - INTERVAL '30 days'
		RETURNING COALESCE(attachments, '[]'::jsonb)
	`); err == nil {
		var hwMedia []string
		for hwRows.Next() {
			var raw []byte
			if hwRows.Scan(&raw) == nil {
				report.OldHomeworkDeleted++
				hwMedia = append(hwMedia, extractJSONURLList(raw)...)
			}
		}
		hwRows.Close()
		if len(hwMedia) > 0 {
			report.HomeworkMediaDeleted = c.DeleteMediaURLs(cleanupCtx, hwMedia...)
		}
	}

	// 3. Old daily teacher period substitutions (> 14 days)
	if tag, err := c.db.Pool.Exec(cleanupCtx, `
		DELETE FROM teacher_substitutions
		WHERE created_at < NOW() - INTERVAL '14 days'
	`); err == nil {
		report.OldSubstitutionsDeleted = int(tag.RowsAffected())
	}

	// 4. Old approved/reviewed parent absence explanations (> 60 days)
	if tag, err := c.db.Pool.Exec(cleanupCtx, `
		DELETE FROM parent_absence_explanations
		WHERE created_at < NOW() - INTERVAL '60 days'
	`); err == nil {
		report.OldAbsenceNotesDeleted = int(tag.RowsAffected())
	}

	// 5. Old resolved (Approved / Rejected) student & staff leave requests (> 90 days)
	if tag, err := c.db.Pool.Exec(cleanupCtx, `
		DELETE FROM student_leaves
		WHERE created_at < NOW() - INTERVAL '90 days'
		  AND LOWER(status) IN ('approved', 'rejected')
	`); err == nil {
		report.OldResolvedLeavesDeleted += int(tag.RowsAffected())
	}
	if tag, err := c.db.Pool.Exec(cleanupCtx, `
		DELETE FROM staff_leaves
		WHERE created_at < NOW() - INTERVAL '90 days'
		  AND LOWER(status) IN ('approved', 'rejected')
	`); err == nil {
		report.OldResolvedLeavesDeleted += int(tag.RowsAffected())
	}

	// 6. Past holiday notices (> 60 days past date_iso)
	cutoffDate := time.Now().AddDate(0, 0, -60).Format("2006-01-02")
	if tag, err := c.db.Pool.Exec(cleanupCtx, `
		DELETE FROM school_holidays
		WHERE date_iso < $1
	`, cutoffDate); err == nil {
		report.PastHolidaysDeleted = int(tag.RowsAffected())
	}

	slog.Info("completed retention cleanup", "report", report)
	return report
}

// StartBackgroundLoop runs periodic notice expiration (every 10m) and full retention cleanup (every 6h).
func (c *CleanupService) StartBackgroundLoop(ctx context.Context) {
	if c == nil || c.db == nil || c.db.Pool == nil {
		return
	}
	go func() {
		// Initial cleanup shortly after startup
		select {
		case <-time.After(15 * time.Second):
			c.RunFullRetentionCleanup(ctx)
		case <-ctx.Done():
			return
		}

		noticeTicker := time.NewTicker(10 * time.Minute)
		retentionTicker := time.NewTicker(6 * time.Hour)
		defer noticeTicker.Stop()
		defer retentionTicker.Stop()

		for {
			select {
			case <-ctx.Done():
				return
			case <-noticeTicker.C:
				c.PurgeExpiredNotices(ctx)
			case <-retentionTicker.C:
				c.RunFullRetentionCleanup(ctx)
			}
		}
	}()
}

// HandleCleanupEndpoint exposes POST /api/v1/maintenance/cleanup for Cloud Scheduler or Admin trigger.
func (c *CleanupService) HandleCleanupEndpoint(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can run retention cleanup"})
		return
	}
	report := c.RunFullRetentionCleanup(r.Context())
	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Cloud SQL & Cloud Storage retention cleanup completed",
		Data:    report,
	})
}
