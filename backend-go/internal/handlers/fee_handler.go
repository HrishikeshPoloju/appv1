package handlers

import (
	"encoding/json"
	"fmt"
	"net/http"
	"strings"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/schoolapp/backend-go/internal/database"
	"github.com/schoolapp/backend-go/internal/models"
)

type FeeHandler struct {
	db *database.DB
}

func NewFeeHandler(db *database.DB) *FeeHandler {
	return &FeeHandler{db: db}
}

type feeStructureRequest struct {
	ClassName     string `json:"class_name"`
	AcademicYear  string `json:"academic_year"`
	TuitionFee    int    `json:"tuition_fee"`
	ExamFee       int    `json:"exam_fee"`
	ActivityFee   int    `json:"activity_fee"`
	OtherFee      int    `json:"other_fee"`
	OtherFeeLabel string `json:"other_fee_label"`
	TermsCount    int    `json:"terms_count"`
	Notes         string `json:"notes"`
}

func (h *FeeHandler) ListFeeStructures(w http.ResponseWriter, r *http.Request) {
	schoolID := getSchoolIDFromRequest(r)

	rows, err := h.db.Pool.Query(r.Context(), `
		SELECT id::text, class_name, academic_year, tuition_fee, exam_fee, activity_fee,
		       other_fee, other_fee_label, terms_count, notes, updated_at
		FROM school_fee_structures
		WHERE school_id = $1::uuid
		ORDER BY
		  CASE
		    WHEN LOWER(class_name) = 'all classes' THEN 0
		    WHEN class_name ~ '^Class [0-9]+$' THEN CAST(substring(class_name from '[0-9]+') AS INT)
		    ELSE 999
		  END ASC,
		  class_name ASC
	`, schoolID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{
			Success: false,
			Error:   "Failed to fetch fee structures: " + err.Error(),
		})
		return
	}
	defer rows.Close()

	list := make([]map[string]interface{}, 0)
	for rows.Next() {
		var id, className, year, otherLabel, notes string
		var tuition, exam, activity, other, terms int
		var updatedAt time.Time
		if scanErr := rows.Scan(&id, &className, &year, &tuition, &exam, &activity, &other, &otherLabel, &terms, &notes, &updatedAt); scanErr == nil {
			if terms <= 0 {
				terms = 3
			}
			termTotal := tuition + exam + activity + other
			list = append(list, map[string]interface{}{
				"id":              id,
				"class_name":      className,
				"academic_year":   year,
				"tuition_fee":     tuition,
				"exam_fee":        exam,
				"activity_fee":    activity,
				"other_fee":       other,
				"other_fee_label": otherLabel,
				"terms_count":     terms,
				"term_total":      termTotal,
				"annual_total":    termTotal * terms,
				"notes":           notes,
				"updated_at":      updatedAt,
			})
		}
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data:    map[string]interface{}{"fee_structures": list},
	})
}

func (h *FeeHandler) UpsertFeeStructure(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can add or modify fee structures"})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	var req feeStructureRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}
	req.ClassName = strings.TrimSpace(req.ClassName)
	if req.ClassName == "" {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "class_name is required"})
		return
	}
	req.AcademicYear = strings.TrimSpace(req.AcademicYear)
	if req.AcademicYear == "" {
		req.AcademicYear = "2026-27"
	}
	if req.TermsCount <= 0 {
		req.TermsCount = 3
	}
	if req.TuitionFee < 0 {
		req.TuitionFee = 0
	}
	if req.ExamFee < 0 {
		req.ExamFee = 0
	}
	if req.ActivityFee < 0 {
		req.ActivityFee = 0
	}
	if req.OtherFee < 0 {
		req.OtherFee = 0
	}

	var id string
	err := h.db.Pool.QueryRow(r.Context(), `
		INSERT INTO school_fee_structures (
			school_id, class_name, academic_year, tuition_fee, exam_fee, activity_fee,
			other_fee, other_fee_label, terms_count, notes, updated_at
		)
		VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8, $9, $10, now())
		ON CONFLICT (school_id, class_name, academic_year) DO UPDATE SET
			tuition_fee = EXCLUDED.tuition_fee,
			exam_fee = EXCLUDED.exam_fee,
			activity_fee = EXCLUDED.activity_fee,
			other_fee = EXCLUDED.other_fee,
			other_fee_label = EXCLUDED.other_fee_label,
			terms_count = EXCLUDED.terms_count,
			notes = EXCLUDED.notes,
			updated_at = now()
		RETURNING id::text
	`, schoolID, req.ClassName, req.AcademicYear, req.TuitionFee, req.ExamFee, req.ActivityFee,
		req.OtherFee, strings.TrimSpace(req.OtherFeeLabel), req.TermsCount, strings.TrimSpace(req.Notes)).Scan(&id)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to save fee structure: " + err.Error()})
		return
	}

	termTotal := req.TuitionFee + req.ExamFee + req.ActivityFee + req.OtherFee
	sendJSON(w, http.StatusCreated, models.ApiResponse{
		Success: true,
		Message: fmt.Sprintf("Fee structure saved for %s", req.ClassName),
		Data: map[string]interface{}{
			"id":              id,
			"class_name":      req.ClassName,
			"academic_year":   req.AcademicYear,
			"tuition_fee":     req.TuitionFee,
			"exam_fee":        req.ExamFee,
			"activity_fee":    req.ActivityFee,
			"other_fee":       req.OtherFee,
			"other_fee_label": strings.TrimSpace(req.OtherFeeLabel),
			"terms_count":     req.TermsCount,
			"term_total":      termTotal,
			"annual_total":    termTotal * req.TermsCount,
			"notes":           strings.TrimSpace(req.Notes),
		},
	})
}

func (h *FeeHandler) UpdateFeeStructure(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can update fee structures"})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	feeID := strings.TrimSpace(chi.URLParam(r, "feeId"))
	var req feeStructureRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}
	req.ClassName = strings.TrimSpace(req.ClassName)
	req.AcademicYear = strings.TrimSpace(req.AcademicYear)
	if req.AcademicYear == "" {
		req.AcademicYear = "2026-27"
	}
	if req.TermsCount <= 0 {
		req.TermsCount = 3
	}

	if !isValidUUID(feeID) {
		h.UpsertFeeStructure(w, r)
		return
	}

	tag, err := h.db.Pool.Exec(r.Context(), `
		UPDATE school_fee_structures
		SET class_name = COALESCE(NULLIF($1, ''), class_name),
		    academic_year = $2,
		    tuition_fee = $3,
		    exam_fee = $4,
		    activity_fee = $5,
		    other_fee = $6,
		    other_fee_label = $7,
		    terms_count = $8,
		    notes = $9,
		    updated_at = now()
		WHERE id = $10::uuid AND school_id = $11::uuid
	`, req.ClassName, req.AcademicYear, req.TuitionFee, req.ExamFee, req.ActivityFee,
		req.OtherFee, strings.TrimSpace(req.OtherFeeLabel), req.TermsCount, strings.TrimSpace(req.Notes),
		feeID, schoolID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to update fee structure: " + err.Error()})
		return
	}
	if tag.RowsAffected() == 0 {
		sendJSON(w, http.StatusNotFound, models.ApiResponse{Success: false, Error: "Fee structure not found"})
		return
	}

	termTotal := req.TuitionFee + req.ExamFee + req.ActivityFee + req.OtherFee
	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Fee structure updated",
		Data: map[string]interface{}{
			"id":              feeID,
			"class_name":      req.ClassName,
			"academic_year":   req.AcademicYear,
			"tuition_fee":     req.TuitionFee,
			"exam_fee":        req.ExamFee,
			"activity_fee":    req.ActivityFee,
			"other_fee":       req.OtherFee,
			"other_fee_label": strings.TrimSpace(req.OtherFeeLabel),
			"terms_count":     req.TermsCount,
			"term_total":      termTotal,
			"annual_total":    termTotal * req.TermsCount,
			"notes":           strings.TrimSpace(req.Notes),
		},
	})
}

func (h *FeeHandler) DeleteFeeStructure(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can delete fee structures"})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	feeID := strings.TrimSpace(chi.URLParam(r, "feeId"))
	if isValidUUID(feeID) {
		_, err := h.db.Pool.Exec(r.Context(), `DELETE FROM school_fee_structures WHERE id = $1::uuid AND school_id = $2::uuid`, feeID, schoolID)
		if err != nil {
			sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to delete fee structure: " + err.Error()})
			return
		}
	}
	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: "Fee structure deleted",
	})
}
