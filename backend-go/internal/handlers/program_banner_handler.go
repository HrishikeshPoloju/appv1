package handlers

import (
	"encoding/json"
	"math"
	"net/http"
	"strings"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/schoolapp/backend-go/internal/database"
	"github.com/schoolapp/backend-go/internal/models"
	"github.com/schoolapp/backend-go/internal/notifications"
)

type ProgramBannerHandler struct {
	db  *database.DB
	fcm *notifications.FCMService
}

func NewProgramBannerHandler(db *database.DB, fcm *notifications.FCMService) *ProgramBannerHandler {
	return &ProgramBannerHandler{db: db, fcm: fcm}
}

type programBannerRequest struct {
	Category      string `json:"category"`
	BadgeText     string `json:"badge_text"`
	Title         string `json:"title"`
	Subtitle      string `json:"subtitle"`
	Description   string `json:"description"`
	FeeText       string `json:"fee_text"`
	ScheduleText  string `json:"schedule_text"`
	TargetClasses string `json:"target_classes"`
	ImageURL      string `json:"image_url"`
	CtaLabel      string `json:"cta_label"`
	DurationDays  int    `json:"duration_days"`
	IsActive      *bool  `json:"is_active"`
	NotifyParents bool   `json:"notify_parents"`
	ResetExpiry   bool   `json:"reset_expiry"`
}

type programEnrollRequest struct {
	StudentID   string `json:"student_id"`
	StudentName string `json:"student_name"`
	ClassName   string `json:"class_name"`
	ParentName  string `json:"parent_name"`
	ParentPhone string `json:"parent_phone"`
	Note        string `json:"note"`
}

type enrollmentStatusRequest struct {
	Status string `json:"status"`
	Note   string `json:"note"`
}

// ListPrograms returns active non-expired banners for Students/Parents/Teachers,
// and all banners (including paused/expired) + enrollment counts for School Admin.
func (h *ProgramBannerHandler) ListPrograms(w http.ResponseWriter, r *http.Request) {
	schoolID := getSchoolIDFromRequest(r)
	isAdmin := isAdminRequest(r)
	includeAll := isAdmin && strings.EqualFold(r.URL.Query().Get("include_all"), "true")
	studentID := strings.TrimSpace(r.URL.Query().Get("student_id"))
	if studentID == "" {
		studentID = strings.TrimSpace(r.Header.Get("X-User-Id"))
	}

	query := `
		SELECT
			p.id::text, p.category, p.badge_text, p.title, p.subtitle, p.description,
			p.fee_text, p.schedule_text, p.target_classes, p.image_url, p.cta_label,
			p.duration_days, p.expires_at, p.is_active, p.created_by, p.created_at,
			COALESCE(e_cnt.total_count, 0),
			COALESCE(e_cnt.enrolled_count, 0),
			COALESCE(my_e.status, '')
		FROM school_program_banners p
		LEFT JOIN (
			SELECT
				program_id,
				COUNT(*)::int AS total_count,
				COUNT(*) FILTER (WHERE UPPER(status) = 'ENROLLED')::int AS enrolled_count
			FROM school_program_enrollments
			WHERE school_id = $1::uuid
			GROUP BY program_id
		) e_cnt ON e_cnt.program_id = p.id
		LEFT JOIN school_program_enrollments my_e
			ON my_e.program_id = p.id AND my_e.student_id = $2
		WHERE p.school_id = $1::uuid
	`
	if !includeAll {
		query += ` AND p.is_active = true AND p.expires_at > now() `
	}
	query += ` ORDER BY p.is_active DESC, p.created_at DESC `

	rows, err := h.db.Pool.Query(r.Context(), query, schoolID, studentID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to fetch school programs: " + err.Error(),
		})
		return
	}
	defer rows.Close()

	now := time.Now()
	programs := make([]map[string]interface{}, 0)
	for rows.Next() {
		var (
			id, category, badge, title, subtitle, description string
			feeText, scheduleText, targetClasses, imageURL    string
			ctaLabel, createdBy, myStatus                     string
			durationDays, totalCount, enrolledCount           int
			expiresAt, createdAt                              time.Time
			isActive                                          bool
		)
		if scanErr := rows.Scan(
			&id, &category, &badge, &title, &subtitle, &description,
			&feeText, &scheduleText, &targetClasses, &imageURL, &ctaLabel,
			&durationDays, &expiresAt, &isActive, &createdBy, &createdAt,
			&totalCount, &enrolledCount, &myStatus,
		); scanErr != nil {
			continue
		}
		isExpired := now.After(expiresAt)
		daysRemaining := 0
		if !isExpired {
			hoursLeft := expiresAt.Sub(now).Hours()
			daysRemaining = int(math.Ceil(hoursLeft / 24.0))
			if daysRemaining < 1 {
				daysRemaining = 1
			}
		}
		programs = append(programs, map[string]interface{}{
			"id":                   id,
			"category":             category,
			"badge_text":           badge,
			"title":                title,
			"subtitle":             subtitle,
			"description":          description,
			"fee_text":             feeText,
			"schedule_text":        scheduleText,
			"target_classes":       targetClasses,
			"image_url":            imageURL,
			"cta_label":            ctaLabel,
			"duration_days":        durationDays,
			"expires_at":           expiresAt,
			"days_remaining":       daysRemaining,
			"is_expired":           isExpired,
			"is_active":            isActive,
			"created_by":           createdBy,
			"created_at":           createdAt,
			"enrollment_count":     totalCount,
			"enrolled_count":       enrolledCount,
			"has_enrolled":         myStatus != "",
			"my_enrollment_status": myStatus,
		})
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data:    map[string]interface{}{"programs": programs},
	})
}

// CreateProgram allows School Admin to publish a new promotional course/sports banner.
func (h *ProgramBannerHandler) CreateProgram(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only School Admin can publish program banners",
		})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	createdBy := strings.TrimSpace(r.Header.Get("X-User-Name"))
	if createdBy == "" {
		createdBy = "School Admin"
	}

	var req programBannerRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}

	req.Title = strings.TrimSpace(req.Title)
	if req.Title == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Program title is required"})
		return
	}
	req.Category = strings.ToUpper(strings.TrimSpace(req.Category))
	if req.Category == "" {
		req.Category = "COURSE"
	}
	req.BadgeText = strings.TrimSpace(req.BadgeText)
	if req.BadgeText == "" {
		switch req.Category {
		case "SPORTS":
			req.BadgeText = "NEW SPORTS"
		case "MARTIAL_ARTS":
			req.BadgeText = "MARTIAL ARTS"
		case "ARTS":
			req.BadgeText = "ARTS & MUSIC"
		case "EVENT":
			req.BadgeText = "CAMPUS EVENT"
		default:
			req.BadgeText = "NEW COURSE"
		}
	}
	req.Subtitle = strings.TrimSpace(req.Subtitle)
	req.Description = strings.TrimSpace(req.Description)
	req.FeeText = strings.TrimSpace(req.FeeText)
	req.ScheduleText = strings.TrimSpace(req.ScheduleText)
	req.TargetClasses = strings.TrimSpace(req.TargetClasses)
	if req.TargetClasses == "" {
		req.TargetClasses = "All Classes"
	}
	req.ImageURL = strings.TrimSpace(req.ImageURL)
	req.CtaLabel = strings.TrimSpace(req.CtaLabel)
	if req.CtaLabel == "" {
		req.CtaLabel = "Join Now"
	}
	if req.DurationDays <= 0 {
		req.DurationDays = 14
	}
	if req.DurationDays > 365 {
		req.DurationDays = 365
	}
	expiresAt := time.Now().Add(time.Duration(req.DurationDays) * 24 * time.Hour)
	isActive := true
	if req.IsActive != nil {
		isActive = *req.IsActive
	}

	var newID string
	err := h.db.Pool.QueryRow(r.Context(), `
		INSERT INTO school_program_banners (
			school_id, category, badge_text, title, subtitle, description,
			fee_text, schedule_text, target_classes, image_url, cta_label,
			duration_days, expires_at, is_active, created_by
		) VALUES (
			$1::uuid, $2, $3, $4, $5, $6,
			$7, $8, $9, $10, $11,
			$12, $13, $14, $15
		)
		RETURNING id::text
	`,
		schoolID, req.Category, req.BadgeText, req.Title, req.Subtitle, req.Description,
		req.FeeText, req.ScheduleText, req.TargetClasses, req.ImageURL, req.CtaLabel,
		req.DurationDays, expiresAt, isActive, createdBy,
	).Scan(&newID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to publish program banner: " + err.Error(),
		})
		return
	}

	// Optional instant FCM notification to all parents & students in this school
	if req.NotifyParents && isActive && h.fcm != nil {
		body := req.Subtitle
		if body == "" {
			body = req.Description
		}
		if body == "" {
			body = "Open EduBridge Home to view details and register your interest."
		}
		_, _ = h.fcm.SendSchoolNotice(r.Context(), schoolID, "ANNOUNCEMENT", req.Title, body, newID, "ALL", "")
	}

	sendJSON(w, http.StatusCreated, models.ApiResponse{
		Success: true,
		Message: "Program banner published successfully",
		Data: map[string]interface{}{
			"id":            newID,
			"duration_days": req.DurationDays,
			"expires_at":    expiresAt,
		},
	})
}

// UpdateProgram allows School Admin to edit, pause/resume, or extend a program banner's days.
func (h *ProgramBannerHandler) UpdateProgram(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only School Admin can update program banners",
		})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	programID := strings.TrimSpace(chi.URLParam(r, "programId"))
	if programID == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "programId is required"})
		return
	}

	var req programBannerRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}

	// Fetch existing record to support partial updates cleanly
	var (
		curCategory, curBadge, curTitle, curSubtitle, curDesc string
		curFee, curSchedule, curTarget, curImage, curCta      string
		curDuration                                           int
		curExpires                                            time.Time
		curActive                                             bool
	)
	err := h.db.Pool.QueryRow(r.Context(), `
		SELECT category, badge_text, title, subtitle, description,
		       fee_text, schedule_text, target_classes, image_url, cta_label,
		       duration_days, expires_at, is_active
		FROM school_program_banners
		WHERE id = $1::uuid AND school_id = $2::uuid
	`, programID, schoolID).Scan(
		&curCategory, &curBadge, &curTitle, &curSubtitle, &curDesc,
		&curFee, &curSchedule, &curTarget, &curImage, &curCta,
		&curDuration, &curExpires, &curActive,
	)
	if err != nil {
		sendJSON(w, http.StatusNotFound, models.ApiResponse{Success: false, Error: "Program banner not found"})
		return
	}

	if v := strings.TrimSpace(req.Category); v != "" {
		curCategory = strings.ToUpper(v)
	}
	if v := strings.TrimSpace(req.BadgeText); v != "" {
		curBadge = v
	}
	if v := strings.TrimSpace(req.Title); v != "" {
		curTitle = v
	}
	if req.Subtitle != "" {
		curSubtitle = strings.TrimSpace(req.Subtitle)
	}
	if req.Description != "" {
		curDesc = strings.TrimSpace(req.Description)
	}
	if req.FeeText != "" {
		curFee = strings.TrimSpace(req.FeeText)
	}
	if req.ScheduleText != "" {
		curSchedule = strings.TrimSpace(req.ScheduleText)
	}
	if v := strings.TrimSpace(req.TargetClasses); v != "" {
		curTarget = v
	}
	if req.ImageURL != "" {
		curImage = strings.TrimSpace(req.ImageURL)
	}
	if v := strings.TrimSpace(req.CtaLabel); v != "" {
		curCta = v
	}
	if req.IsActive != nil {
		curActive = *req.IsActive
	}
	if req.DurationDays > 0 {
		if req.DurationDays > 365 {
			req.DurationDays = 365
		}
		curDuration = req.DurationDays
		if req.ResetExpiry || time.Now().After(curExpires) {
			curExpires = time.Now().Add(time.Duration(curDuration) * 24 * time.Hour)
		}
	}

	_, err = h.db.Pool.Exec(r.Context(), `
		UPDATE school_program_banners
		SET category = $3, badge_text = $4, title = $5, subtitle = $6, description = $7,
		    fee_text = $8, schedule_text = $9, target_classes = $10, image_url = $11,
		    cta_label = $12, duration_days = $13, expires_at = $14, is_active = $15,
		    updated_at = now()
		WHERE id = $1::uuid AND school_id = $2::uuid
	`,
		programID, schoolID,
		curCategory, curBadge, curTitle, curSubtitle, curDesc,
		curFee, curSchedule, curTarget, curImage, curCta,
		curDuration, curExpires, curActive,
	)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to update program banner: " + err.Error(),
		})
		return
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Program banner updated",
		Data: map[string]interface{}{
			"id":            programID,
			"duration_days": curDuration,
			"expires_at":    curExpires,
			"is_active":     curActive,
		},
	})
}

// DeleteProgram permanently removes a program banner for the school.
func (h *ProgramBannerHandler) DeleteProgram(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only School Admin can delete program banners",
		})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	programID := strings.TrimSpace(chi.URLParam(r, "programId"))
	if programID == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "programId is required"})
		return
	}

	tag, err := h.db.Pool.Exec(r.Context(), `
		DELETE FROM school_program_banners
		WHERE id = $1::uuid AND school_id = $2::uuid
	`, programID, schoolID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to delete program banner: " + err.Error(),
		})
		return
	}
	if tag.RowsAffected() == 0 {
		sendJSON(w, http.StatusNotFound, models.ApiResponse{Success: false, Error: "Program banner not found"})
		return
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Program banner deleted",
	})
}

// EnrollInProgram lets a Student or Parent express 1-tap interest / join a published program.
func (h *ProgramBannerHandler) EnrollInProgram(w http.ResponseWriter, r *http.Request) {
	schoolID := getSchoolIDFromRequest(r)
	programID := strings.TrimSpace(chi.URLParam(r, "programId"))
	if programID == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "programId is required"})
		return
	}

	var req programEnrollRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}
	req.StudentID = strings.TrimSpace(req.StudentID)
	if req.StudentID == "" {
		req.StudentID = strings.TrimSpace(r.Header.Get("X-User-Id"))
	}
	req.StudentName = strings.TrimSpace(req.StudentName)
	if req.StudentID == "" || req.StudentName == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{
			Success: false,
			Error:   "student_id and student_name are required",
		})
		return
	}

	// Ensure program exists, belongs to this school, is active, and not expired
	var isActive bool
	var expiresAt time.Time
	err := h.db.Pool.QueryRow(r.Context(), `
		SELECT is_active, expires_at
		FROM school_program_banners
		WHERE id = $1::uuid AND school_id = $2::uuid
	`, programID, schoolID).Scan(&isActive, &expiresAt)
	if err != nil {
		sendJSON(w, http.StatusNotFound, models.ApiResponse{Success: false, Error: "Program not found"})
		return
	}
	if !isActive || time.Now().After(expiresAt) {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "This program registration is no longer active"})
		return
	}

	var enrollmentID, status string
	err = h.db.Pool.QueryRow(r.Context(), `
		INSERT INTO school_program_enrollments (
			school_id, program_id, student_id, student_name, class_name,
			parent_name, parent_phone, note, status
		) VALUES (
			$1::uuid, $2::uuid, $3, $4, $5,
			$6, $7, $8, 'INTERESTED'
		)
		ON CONFLICT (program_id, student_id) DO UPDATE SET
			student_name = EXCLUDED.student_name,
			class_name = COALESCE(NULLIF(EXCLUDED.class_name, ''), school_program_enrollments.class_name),
			parent_name = COALESCE(NULLIF(EXCLUDED.parent_name, ''), school_program_enrollments.parent_name),
			parent_phone = COALESCE(NULLIF(EXCLUDED.parent_phone, ''), school_program_enrollments.parent_phone),
			note = COALESCE(NULLIF(EXCLUDED.note, ''), school_program_enrollments.note),
			updated_at = now()
		RETURNING id::text, status
	`,
		schoolID, programID, req.StudentID, req.StudentName, strings.TrimSpace(req.ClassName),
		strings.TrimSpace(req.ParentName), strings.TrimSpace(req.ParentPhone), strings.TrimSpace(req.Note),
	).Scan(&enrollmentID, &status)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to register interest: " + err.Error(),
		})
		return
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Enrollment request submitted! School office will confirm shortly.",
		Data: map[string]interface{}{
			"id":     enrollmentID,
			"status": status,
		},
	})
}

// ListProgramEnrollments returns student sign-ups across all programs (or filtered by ?program_id=...) for Admin.
func (h *ProgramBannerHandler) ListProgramEnrollments(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only School Admin can view program enrollments",
		})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	programID := strings.TrimSpace(r.URL.Query().Get("program_id"))

	query := `
		SELECT
			e.id::text, e.program_id::text, p.title, p.category,
			e.student_id, e.student_name, e.class_name,
			e.parent_name, e.parent_phone, e.note, e.status, e.created_at
		FROM school_program_enrollments e
		INNER JOIN school_program_banners p ON p.id = e.program_id
		WHERE e.school_id = $1::uuid
	`
	args := []interface{}{schoolID}
	if programID != "" {
		query += ` AND e.program_id = $2::uuid `
		args = append(args, programID)
	}
	query += ` ORDER BY e.created_at DESC `

	rows, err := h.db.Pool.Query(r.Context(), query, args...)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to fetch program enrollments: " + err.Error(),
		})
		return
	}
	defer rows.Close()

	list := make([]map[string]interface{}, 0)
	for rows.Next() {
		var (
			id, pID, pTitle, pCategory, studentID, studentName string
			className, parentName, parentPhone, note, status   string
			createdAt                                          time.Time
		)
		if scanErr := rows.Scan(
			&id, &pID, &pTitle, &pCategory,
			&studentID, &studentName, &className,
			&parentName, &parentPhone, &note, &status, &createdAt,
		); scanErr != nil {
			continue
		}
		list = append(list, map[string]interface{}{
			"id":               id,
			"program_id":       pID,
			"program_title":    pTitle,
			"program_category": pCategory,
			"student_id":       studentID,
			"student_name":     studentName,
			"class_name":       className,
			"parent_name":      parentName,
			"parent_phone":     parentPhone,
			"note":             note,
			"status":           status,
			"created_at":       createdAt,
		})
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data:    map[string]interface{}{"enrollments": list},
	})
}

// UpdateEnrollmentStatus lets School Admin update a student's enrollment status.
func (h *ProgramBannerHandler) UpdateEnrollmentStatus(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{
			Success: false,
			Error:   "Only School Admin can update enrollment status",
		})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	enrollmentID := strings.TrimSpace(chi.URLParam(r, "enrollmentId"))
	if enrollmentID == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "enrollmentId is required"})
		return
	}

	var req enrollmentStatusRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}
	status := strings.ToUpper(strings.TrimSpace(req.Status))
	switch status {
	case "INTERESTED", "CONTACTED", "ENROLLED", "DECLINED":
	default:
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{
			Success: false,
			Error:   "status must be INTERESTED, CONTACTED, ENROLLED, or DECLINED",
		})
		return
	}

	tag, err := h.db.Pool.Exec(r.Context(), `
		UPDATE school_program_enrollments
		SET status = $3,
		    note = CASE WHEN $4 <> '' THEN $4 ELSE note END,
		    updated_at = now()
		WHERE id = $1::uuid AND school_id = $2::uuid
	`, enrollmentID, schoolID, status, strings.TrimSpace(req.Note))
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to update enrollment status: " + err.Error(),
		})
		return
	}
	if tag.RowsAffected() == 0 {
		sendJSON(w, http.StatusNotFound, models.ApiResponse{Success: false, Error: "Enrollment not found"})
		return
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Enrollment status updated",
		Data:    map[string]interface{}{"id": enrollmentID, "status": status},
	})
}
