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

// GET /api/v1/fees/ledger?class_id=...&term=Term%201&academic_year=2026-27
func (h *FeeHandler) GetClassFeeLedger(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can view the school fee ledger"})
		return
	}
	schoolID := getSchoolIDFromRequest(r)
	classID := strings.TrimSpace(r.URL.Query().Get("class_id"))
	termName := strings.TrimSpace(r.URL.Query().Get("term"))
	if termName == "" {
		termName = "Term 1"
	}
	academicYear := strings.TrimSpace(r.URL.Query().Get("academic_year"))
	if academicYear == "" {
		academicYear = "2026-27"
	}

	rows, err := h.db.Pool.Query(r.Context(), `
		SELECT
			u.id::text,
			COALESCE(u.full_name, ''),
			COALESCE(u.roll_no, ''),
			COALESCE(u.student_code, ''),
			COALESCE(u.class_name, ''),
			COALESCE(u.section, ''),
			COALESCE(NULLIF(u.parent_phone, ''), u.phone, ''),
			COALESCE(
				NULLIF(sfr.total_amount, 0),
				(
					SELECT (fs.tuition_fee + fs.exam_fee + fs.activity_fee + fs.other_fee)
					FROM school_fee_structures fs
					WHERE fs.school_id = u.school_id
					  AND (LOWER(fs.class_name) = LOWER(COALESCE(u.class_name, '')) OR LOWER(fs.class_name) = 'all classes')
					ORDER BY CASE WHEN LOWER(fs.class_name) = LOWER(COALESCE(u.class_name, '')) THEN 0 ELSE 1 END
					LIMIT 1
				),
				0
			) AS total_amount,
			COALESCE(sfr.paid_amount, 0) AS paid_amount,
			COALESCE(NULLIF(sfr.status, ''), 'UNPAID') AS status,
			COALESCE(sfr.payment_mode, '') AS payment_mode,
			COALESCE(sfr.receipt_no, '') AS receipt_no,
			COALESCE(sfr.notes, '') AS notes,
			COALESCE(sfr.updated_by, '') AS updated_by,
			COALESCE(to_char(sfr.updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'), '') AS updated_at
		FROM users u
		LEFT JOIN student_fee_records sfr
		  ON sfr.school_id = u.school_id
		 AND sfr.student_id = u.id
		 AND sfr.academic_year = $2
		 AND sfr.term_name = $3
		WHERE u.school_id = $1::uuid
		  AND u.role = 'STUDENT'
		  AND u.is_active = true
		  AND (
			$4 = ''
			OR LOWER(COALESCE(u.class_id, '')) = LOWER($4)
			OR LOWER(COALESCE(u.class_name, '')) = LOWER($4)
			OR LOWER(COALESCE(u.class_name, '') || ' - ' || COALESCE(u.section, '')) = LOWER($4)
			OR LOWER(COALESCE(u.class_name, '') || ' – Section ' || COALESCE(u.section, '')) = LOWER($4)
		  )
		ORDER BY COALESCE(u.roll_no, '999') ASC, u.full_name ASC
	`, schoolID, academicYear, termName, classID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to fetch fee ledger: " + err.Error()})
		return
	}
	defer rows.Close()

	records := make([]map[string]interface{}, 0)
	paidCount, partialCount, unpaidCount := 0, 0, 0
	for rows.Next() {
		var studentID, fullName, rollNo, studentCode, className, section, parentPhone string
		var totalAmt, paidAmt int
		var status, paymentMode, receiptNo, notes, updatedBy, updatedAt string
		if sErr := rows.Scan(
			&studentID, &fullName, &rollNo, &studentCode, &className, &section, &parentPhone,
			&totalAmt, &paidAmt, &status, &paymentMode, &receiptNo, &notes, &updatedBy, &updatedAt,
		); sErr == nil {
			switch strings.ToUpper(status) {
			case "PAID":
				paidCount++
			case "PARTIAL":
				partialCount++
			default:
				status = "UNPAID"
				unpaidCount++
			}
			records = append(records, map[string]interface{}{
				"student_id":    studentID,
				"full_name":     fullName,
				"roll_no":       rollNo,
				"student_code":  studentCode,
				"class_name":    className,
				"section":       section,
				"parent_phone":  parentPhone,
				"academic_year": academicYear,
				"term_name":     termName,
				"total_amount":  totalAmt,
				"paid_amount":   paidAmt,
				"status":        strings.ToUpper(status),
				"payment_mode":  paymentMode,
				"receipt_no":    receiptNo,
				"notes":         notes,
				"updated_by":    updatedBy,
				"updated_at":    updatedAt,
			})
		}
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data: map[string]interface{}{
			"records":       records,
			"paid_count":    paidCount,
			"partial_count": partialCount,
			"unpaid_count":  unpaidCount,
			"term_name":     termName,
			"academic_year": academicYear,
		},
	})
}

// POST /api/v1/fees/ledger/mark (Risk-free office recording: Cash / School QR / Bank Transfer)
func (h *FeeHandler) MarkStudentFeeStatus(w http.ResponseWriter, r *http.Request) {
	if !isAdminRequest(r) {
		sendJSON(w, http.StatusForbidden, models.ApiResponse{Success: false, Error: "Only School Admin can update student fee status"})
		return
	}
	schoolID := getSchoolIDFromRequest(r)

	var req struct {
		StudentID    string `json:"student_id"`
		AcademicYear string `json:"academic_year"`
		TermName     string `json:"term_name"`
		TotalAmount  int    `json:"total_amount"`
		PaidAmount   int    `json:"paid_amount"`
		Status       string `json:"status"`
		PaymentMode  string `json:"payment_mode"`
		ReceiptNo    string `json:"receipt_no"`
		Notes        string `json:"notes"`
		UpdatedBy    string `json:"updated_by"`
	}
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Invalid JSON payload"})
		return
	}
	req.StudentID = strings.TrimSpace(req.StudentID)
	if !isValidUUID(req.StudentID) {
		sendJSON(w, http.StatusBadRequest, models.ApiResponse{Success: false, Error: "Valid student_id is required"})
		return
	}
	if strings.TrimSpace(req.AcademicYear) == "" {
		req.AcademicYear = "2026-27"
	}
	if strings.TrimSpace(req.TermName) == "" {
		req.TermName = "Term 1"
	}
	status := strings.ToUpper(strings.TrimSpace(req.Status))
	if status != "PAID" && status != "PARTIAL" && status != "UNPAID" {
		if req.PaidAmount <= 0 {
			status = "UNPAID"
		} else if req.TotalAmount > 0 && req.PaidAmount >= req.TotalAmount {
			status = "PAID"
		} else {
			status = "PARTIAL"
		}
	}
	if status == "UNPAID" {
		req.PaidAmount = 0
		req.PaymentMode = ""
		req.ReceiptNo = ""
	} else {
		if status == "PAID" && req.PaidAmount <= 0 && req.TotalAmount > 0 {
			req.PaidAmount = req.TotalAmount
		}
		if strings.TrimSpace(req.PaymentMode) == "" {
			req.PaymentMode = "Cash"
		}
		if strings.TrimSpace(req.ReceiptNo) == "" {
			shortID := strings.ToUpper(req.StudentID[:6])
			req.ReceiptNo = fmt.Sprintf("RCP-%d-%s", time.Now().Year(), shortID)
		}
	}

	var id string
	err := h.db.Pool.QueryRow(r.Context(), `
		INSERT INTO student_fee_records (
			school_id, student_id, academic_year, term_name,
			total_amount, paid_amount, status, payment_mode, receipt_no, notes, updated_by, updated_at
		)
		VALUES ($1::uuid, $2::uuid, $3, $4, $5, $6, $7, $8, $9, $10, $11, now())
		ON CONFLICT (school_id, student_id, academic_year, term_name) DO UPDATE SET
			total_amount = CASE WHEN EXCLUDED.total_amount > 0 THEN EXCLUDED.total_amount ELSE student_fee_records.total_amount END,
			paid_amount = EXCLUDED.paid_amount,
			status = EXCLUDED.status,
			payment_mode = EXCLUDED.payment_mode,
			receipt_no = CASE WHEN EXCLUDED.receipt_no <> '' THEN EXCLUDED.receipt_no ELSE student_fee_records.receipt_no END,
			notes = EXCLUDED.notes,
			updated_by = EXCLUDED.updated_by,
			updated_at = now()
		RETURNING id::text
	`, schoolID, req.StudentID, req.AcademicYear, req.TermName,
		req.TotalAmount, req.PaidAmount, status, strings.TrimSpace(req.PaymentMode),
		strings.TrimSpace(req.ReceiptNo), strings.TrimSpace(req.Notes), strings.TrimSpace(req.UpdatedBy)).Scan(&id)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to save fee status: " + err.Error()})
		return
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Message: fmt.Sprintf("Marked as %s", status),
		Data: map[string]interface{}{
			"id":            id,
			"student_id":    req.StudentID,
			"academic_year": req.AcademicYear,
			"term_name":     req.TermName,
			"total_amount":  req.TotalAmount,
			"paid_amount":   req.PaidAmount,
			"status":        status,
			"payment_mode":  req.PaymentMode,
			"receipt_no":    req.ReceiptNo,
			"notes":         req.Notes,
		},
	})
}

// GET /api/v1/students/{studentId}/fee-status
func (h *FeeHandler) GetStudentFeeStatus(w http.ResponseWriter, r *http.Request) {
	schoolID := getSchoolIDFromRequest(r)
	studentID := strings.TrimSpace(chi.URLParam(r, "studentId"))
	if !isValidUUID(studentID) {
		sendJSON(w, http.StatusOK, models.ApiResponse{
			Success: true,
			Data:    map[string]interface{}{"records": []interface{}{}},
		})
		return
	}

	rows, err := h.db.Pool.Query(r.Context(), `
		SELECT academic_year, term_name, total_amount, paid_amount, status,
		       COALESCE(payment_mode, ''), COALESCE(receipt_no, ''), COALESCE(notes, ''),
		       COALESCE(updated_by, ''), COALESCE(to_char(updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'), '')
		FROM student_fee_records
		WHERE school_id = $1::uuid AND student_id = $2::uuid
		ORDER BY academic_year DESC, term_name ASC
	`, schoolID, studentID)
	if err != nil {
		sendJSON(w, http.StatusInternalServerError, models.ApiResponse{Success: false, Error: "Failed to fetch student fee status: " + err.Error()})
		return
	}
	defer rows.Close()

	records := make([]map[string]interface{}, 0)
	for rows.Next() {
		var ay, term, status, mode, receiptNo, notes, updatedBy, updatedAt string
		var totalAmt, paidAmt int
		if sErr := rows.Scan(&ay, &term, &totalAmt, &paidAmt, &status, &mode, &receiptNo, &notes, &updatedBy, &updatedAt); sErr == nil {
			records = append(records, map[string]interface{}{
				"student_id":    studentID,
				"academic_year": ay,
				"term_name":     term,
				"total_amount":  totalAmt,
				"paid_amount":   paidAmt,
				"status":        strings.ToUpper(status),
				"payment_mode":  mode,
				"receipt_no":    receiptNo,
				"notes":         notes,
				"updated_by":    updatedBy,
				"updated_at":    updatedAt,
			})
		}
	}

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data:    map[string]interface{}{"records": records},
	})
}
