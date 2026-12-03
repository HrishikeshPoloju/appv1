package handlers

import (
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/jackc/pgx/v5"
	"github.com/schoolapp/backend-go/internal/database"
	"github.com/schoolapp/backend-go/internal/middleware"
	"github.com/schoolapp/backend-go/internal/models"
	"github.com/schoolapp/backend-go/internal/notifications"
)

type PostHandler struct {
	db      *database.DB
	fcm     *notifications.FCMService
	cleanup *CleanupService
}

func NewPostHandler(db *database.DB, fcm *notifications.FCMService, cleanup *CleanupService) *PostHandler {
	return &PostHandler{db: db, fcm: fcm, cleanup: cleanup}
}

func computeNoticeStatus(startsAt, expiresAt *time.Time, now time.Time) string {
	if startsAt != nil && startsAt.After(now) {
		return "SCHEDULED"
	}
	if expiresAt != nil && expiresAt.Before(now) {
		return "EXPIRED"
	}
	return "ACTIVE"
}

// splitGradeAndSection extracts normalized grade digits (e.g. "8", "10") and section letters (e.g. "a", "c")
// from formats such as "class-8a", "class-8-c", "Class 8 - Section A", "Class 8", or "10B".
func splitGradeAndSection(raw string) (string, string) {
	cleaned := strings.ToLower(strings.TrimSpace(raw))
	cleaned = strings.NewReplacer(
		"section", " ",
		"class-", " ",
		"class ", " ",
		"class", " ",
		"–", " ",
		"—", " ",
		"-", " ",
		"_", " ",
	).Replace(cleaned)

	parts := strings.Fields(cleaned)
	if len(parts) == 0 {
		return "", ""
	}
	// Handle compact form like "8a" or "10b" where grade digits and section letters are joined
	if len(parts) == 1 {
		token := parts[0]
		digitEnd := 0
		for digitEnd < len(token) && token[digitEnd] >= '0' && token[digitEnd] <= '9' {
			digitEnd++
		}
		if digitEnd > 0 && digitEnd < len(token) {
			return token[:digitEnd], token[digitEnd:]
		}
		return token, ""
	}
	return parts[0], parts[len(parts)-1]
}

func matchesNoticeAudience(targetType, targetAudience, studentClassID string) bool {
	tt := strings.ToUpper(strings.TrimSpace(targetType))
	ta := strings.ToLower(strings.TrimSpace(targetAudience))
	if tt == "" || tt == "ALL" || ta == "" || ta == "all school" || ta == "entire school" || ta == "all" {
		return true
	}
	cls := strings.ToLower(strings.TrimSpace(studentClassID))
	if cls == "" {
		return true
	}

	studentGrade, studentSec := splitGradeAndSection(cls)
	targetGrade, targetSec := splitGradeAndSection(ta)
	if targetGrade == "" {
		return true
	}

	if tt == "SECTION" || targetSec != "" {
		if studentSec == "" {
			return studentGrade == targetGrade
		}
		return studentGrade == targetGrade && studentSec == targetSec
	}
	return studentGrade == targetGrade
}

func (h *PostHandler) ListPosts(w http.ResponseWriter, r *http.Request) {
	user := middleware.GetUserFromContext(r.Context())
	schoolID := "00000000-0000-0000-0000-000000000001"
	if user != nil && user.SchoolID != "" {
		schoolID = user.SchoolID
	}
	role := strings.ToUpper(strings.TrimSpace(r.Header.Get("x-user-role")))
	isStaff := role == "ADMIN" || role == "TEACHER"
	studentClassID := strings.TrimSpace(r.Header.Get("x-class-id"))

	// Auto-purge expired notices from Cloud SQL and Cloud Storage before serving Latest Notices
	if h.cleanup != nil {
		h.cleanup.PurgeExpiredNoticesIfDue(r.Context())
	}

	query := `
		SELECT p.id, p.school_id, p.author_id, COALESCE(u.full_name, 'School Admin'), p.title, p.content, p.category,
		       p.target_type, COALESCE(p.target_audience, 'Entire School'), COALESCE(p.image_url, ''),
		       COALESCE(p.attachments, '[]'::jsonb),
		       p.starts_at, COALESCE(p.expires_at, p.created_at + INTERVAL '24 hours') AS effective_expires_at,
		       p.is_pinned, p.created_at
		FROM posts p
		LEFT JOIN users u ON u.id = p.author_id
		WHERE p.school_id = $1
		  AND COALESCE(p.expires_at, p.created_at + INTERVAL '24 hours') > NOW()
		ORDER BY p.is_pinned DESC, p.created_at DESC
		LIMIT 50
	`
	rows, err := h.db.Pool.Query(r.Context(), query, schoolID)
	if err != nil {
		sendJSON(w, http.StatusOK, models.ApiResponse{
			Success: true,
			Data: map[string]interface{}{
				"posts": []models.Post{},
			},
		})
		return
	}
	defer rows.Close()

	now := time.Now()
	posts := make([]models.Post, 0)
	for rows.Next() {
		var p models.Post
		var attachmentsRaw []byte
		if err := rows.Scan(
			&p.ID, &p.SchoolID, &p.AuthorID, &p.AuthorName, &p.Title, &p.Content, &p.Category,
			&p.TargetType, &p.TargetAudience, &p.ImageURL, &attachmentsRaw,
			&p.StartsAt, &p.ExpiresAt, &p.IsPinned, &p.CreatedAt,
		); err == nil {
			p.Attachments = extractJSONURLList(attachmentsRaw)
			p.Status = computeNoticeStatus(p.StartsAt, p.ExpiresAt, now)
			// Never return expired notices to any role
			if p.Status == "EXPIRED" {
				continue
			}
			// Students & Parents only see currently active notices matching their class/section audience
			if !isStaff {
				if p.Status != "ACTIVE" {
					continue
				}
				if !matchesNoticeAudience(p.TargetType, p.TargetAudience, studentClassID) {
					continue
				}
			}
			posts = append(posts, p)
		}
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data:    map[string]interface{}{"posts": posts},
	})
}

func (h *PostHandler) CreateBroadcast(w http.ResponseWriter, r *http.Request) {
	user := middleware.GetUserFromContext(r.Context())
	var req struct {
		Title          string   `json:"title"`
		Content        string   `json:"content"`
		Category       string   `json:"category"`
		TargetType     string   `json:"target_type"`
		TargetClassID  *string  `json:"target_class_id"`
		TargetAudience string   `json:"target_audience"`
		ImageURL       string   `json:"image_url"`
		StartsAt       string   `json:"starts_at"`
		ExpiresAt      string   `json:"expires_at"`
		AuthorName     string   `json:"author_name"`
		Attachments    []string `json:"attachments"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}

	schoolID := "00000000-0000-0000-0000-000000000001"
	if user != nil && user.SchoolID != "" {
		schoolID = user.SchoolID
	}

	authorID, _, actorErr := resolveOrCreateActorUUID(r.Context(), h.db, r, schoolID, req.AuthorName, "ADMIN")
	if actorErr != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: actorErr.Error()})
		return
	}

	req.Category = strings.ToUpper(strings.TrimSpace(req.Category))
	switch req.Category {
	case "CIRCULAR", "EVENT", "EMERGENCY", "ACADEMIC", "FEES":
		// valid post_category enum
	default:
		req.Category = "CIRCULAR"
	}
	// Normalize target_type against post_target enum while keeping exact audience in target_audience
	req.TargetType = strings.ToUpper(strings.TrimSpace(req.TargetType))
	if req.TargetType == "" {
		req.TargetType = "ALL"
	}
	if req.TargetType != "ALL" && req.TargetType != "CLASS" && req.TargetType != "SECTION" {
		req.TargetType = "CLASS"
	}
	if strings.TrimSpace(req.TargetAudience) == "" {
		req.TargetAudience = "Entire School"
	}

	now := time.Now().UTC()
	var startsAt *time.Time
	if strings.TrimSpace(req.StartsAt) != "" {
		if parsed, err := time.Parse(time.RFC3339, strings.TrimSpace(req.StartsAt)); err == nil {
			startsAt = &parsed
		}
	}
	baseStart := now
	if startsAt != nil && startsAt.After(now) {
		baseStart = *startsAt
	}

	var expiresAt *time.Time
	if strings.TrimSpace(req.ExpiresAt) != "" {
		if parsed, err := time.Parse(time.RFC3339, strings.TrimSpace(req.ExpiresAt)); err == nil && parsed.After(baseStart) {
			expiresAt = &parsed
		}
	}
	// Enforce automatic 24-hour default expiry whenever no explicit valid expiry is supplied
	if expiresAt == nil {
		defaultExpiry := baseStart.Add(24 * time.Hour)
		expiresAt = &defaultExpiry
	}

	query := `
		INSERT INTO posts (school_id, author_id, title, content, category, target_type, target_class_id, target_audience, image_url, starts_at, expires_at, attachments)
		VALUES ($1, $2::uuid, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12)
		RETURNING id::text, created_at
	`
	attachmentsJSON, _ := json.Marshal(req.Attachments)
	var id string
	var createdAt time.Time
	err := h.db.Pool.QueryRow(
		r.Context(), query,
		schoolID, authorID, req.Title, req.Content, req.Category, req.TargetType,
		req.TargetClassID, req.TargetAudience, strings.TrimSpace(req.ImageURL), startsAt, expiresAt, attachmentsJSON,
	).Scan(&id, &createdAt)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to save broadcast post: " + err.Error()})
		return
	}

	status := computeNoticeStatus(startsAt, expiresAt, time.Now())

	// Send FREE real-time FCM push notification immediately if ACTIVE (strictly isolated to school topic)
	fcmMsgID := ""
	if h.fcm != nil && status == "ACTIVE" {
		if msgID, pushErr := h.fcm.SendSchoolNotice(r.Context(), schoolID, req.Category, req.Title, req.Content, id, req.TargetType, req.TargetAudience); pushErr == nil {
			fcmMsgID = msgID
		}
	}

	sendJSON(w, http.StatusAccepted, models.ApiResponse{
		Success: true,
		Message: "Notice published successfully",
		Data: map[string]interface{}{
			"post_id":         id,
			"status":          status,
			"image_url":       strings.TrimSpace(req.ImageURL),
			"starts_at":       startsAt,
			"expires_at":      expiresAt,
			"target_audience": req.TargetAudience,
			"fcm_topic":       notifications.SchoolNoticeTopic(schoolID),
			"fcm_message_id":  fcmMsgID,
		},
	})
}

func (h *PostHandler) DeletePost(w http.ResponseWriter, r *http.Request) {
	postID := strings.TrimSpace(chi.URLParam(r, "postId"))
	if postID == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{
			Success: false,
			Error:   "Missing notice ID",
		})
		return
	}

	user := middleware.GetUserFromContext(r.Context())
	role := strings.ToUpper(strings.TrimSpace(r.Header.Get("x-user-role")))
	if user != nil && string(user.Role) != "" {
		role = strings.ToUpper(strings.TrimSpace(string(user.Role)))
	}
	if role != "TEACHER" && role != "ADMIN" {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only Teachers and Admins can delete notices",
		})
		return
	}

	schoolID := getSchoolIDFromRequest(r)

	var imgURL string
	var attachmentsRaw []byte
	err := h.db.Pool.QueryRow(r.Context(), `
		DELETE FROM posts
		WHERE id::text = $1 AND school_id::text = $2
		RETURNING COALESCE(image_url, ''), COALESCE(attachments, '[]'::jsonb)
	`, postID, schoolID).Scan(&imgURL, &attachmentsRaw)
	if err != nil {
		if errors.Is(err, pgx.ErrNoRows) {
			sendJSON(w, http.StatusNotFound, models.ApiResponse{
				Success: false,
				Error:   "Notice not found or already deleted",
			})
			return
		}
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to delete notice: " + err.Error(),
		})
		return
	}

	if h.cleanup != nil {
		urls := extractJSONURLList(attachmentsRaw)
		if imgURL != "" {
			urls = append(urls, imgURL)
		}
		h.cleanup.DeleteMediaURLs(r.Context(), urls...)
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Notice deleted from database and cloud storage",
	})
}
