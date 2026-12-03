package handlers

import (
	"net/http"
	"strings"
	"sync"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/schoolapp/backend-go/internal/database"
	"github.com/schoolapp/backend-go/internal/models"
)

// BundleHandler aggregates multiple class-scoped read queries into a single
// HTTP round-trip so switching classes makes 1 Cloud Run call instead of 6-8.
type BundleHandler struct {
	db *database.DB
}

func NewBundleHandler(db *database.DB) *BundleHandler {
	return &BundleHandler{db: db}
}

func (h *BundleHandler) GetClassBundle(w http.ResponseWriter, r *http.Request) {
	classID := strings.TrimSpace(chi.URLParam(r, "classId"))
	if classID == "" {
		classID = "class-10a"
	}
	schoolID := getSchoolIDFromRequest(r)
	ctx := r.Context()

	var (
		wg               sync.WaitGroup
		subjectNames     = make([]string, 0)
		affectedClassIDs = make([]string, 0)
		exams            = make([]models.ExamItem, 0)
		students         = make([]models.User, 0)
		homework         = make([]map[string]interface{}, 0)
		notes            = make([]models.AcademicNote, 0)
		discussions      = make([]models.Discussion, 0)
	)

	// 1. Class-wide subjects across all sections of this class in this school
	wg.Add(1)
	go func() {
		defer wg.Done()
		_, sectionIDs := resolveClassSectionsForSchool(ctx, h.db, schoolID, classID)
		affectedClassIDs = sectionIDs
		rows, err := h.db.Pool.Query(ctx, `
			SELECT subject_name
			FROM class_subjects
			WHERE school_id = $1::uuid AND class_id = ANY($2)
			ORDER BY created_at ASC, subject_name ASC
		`, schoolID, sectionIDs)
		if err != nil {
			return
		}
		defer rows.Close()
		seen := make(map[string]bool)
		for rows.Next() {
			var name string
			if rows.Scan(&name) == nil {
				clean := strings.TrimSpace(name)
				key := strings.ToLower(clean)
				if clean != "" && !seen[key] {
					seen[key] = true
					subjectNames = append(subjectNames, clean)
				}
			}
		}
	}()

	// 2. Class exams
	wg.Add(1)
	go func() {
		defer wg.Done()
		rows, err := h.db.Pool.Query(ctx, `
			SELECT id, school_id, title, term, academic_year, COALESCE(class_id, 'ALL'), COALESCE(start_date::text, ''), created_at
			FROM exams
			WHERE school_id = $1 AND (class_id = $2 OR class_id = 'ALL')
			ORDER BY created_at ASC
		`, schoolID, classID)
		if err != nil {
			return
		}
		defer rows.Close()
		for rows.Next() {
			var e models.ExamItem
			if rows.Scan(&e.ID, &e.SchoolID, &e.Title, &e.Term, &e.AcademicYear, &e.ClassID, &e.StartDate, &e.CreatedAt) == nil {
				exams = append(exams, e)
			}
		}
	}()

	// 3. Class student roster
	wg.Add(1)
	go func() {
		defer wg.Done()
		rows, err := h.db.Pool.Query(ctx, `
			SELECT id, school_id, full_name, phone, role,
			       COALESCE(class_id, ''), COALESCE(class_name, ''), COALESCE(section, ''),
			       COALESCE(roll_no, ''), COALESCE(student_code, ''), COALESCE(parent_phone, ''),
			       COALESCE(parent_email, ''), COALESCE(address, ''),
			       COALESCE(verification_status, 'VERIFIED'), is_profile_locked, created_at
			FROM users
			WHERE school_id = $1 AND class_id = $2 AND role = 'STUDENT'
			ORDER BY roll_no ASC, full_name ASC
		`, schoolID, classID)
		if err != nil {
			return
		}
		defer rows.Close()
		for rows.Next() {
			var s models.User
			if rows.Scan(
				&s.ID, &s.SchoolID, &s.FullName, &s.Phone, &s.Role,
				&s.ClassID, &s.ClassName, &s.Section,
				&s.RollNo, &s.StudentCode, &s.ParentPhone,
				&s.ParentEmail, &s.Address,
				&s.VerificationStatus, &s.IsProfileLocked, &s.CreatedAt,
			) == nil {
				students = append(students, s)
			}
		}
	}()

	// 4. Homework assignments
	wg.Add(1)
	go func() {
		defer wg.Done()
		rows, err := h.db.Pool.Query(ctx, `
			SELECT id::text, class_id, COALESCE(teacher_name, 'Faculty'), subject_name, title, description, due_date, created_at
			FROM homework_assignments
			WHERE school_id = $1 AND class_id = $2
			ORDER BY created_at DESC
			LIMIT 50
		`, schoolID, classID)
		if err != nil {
			return
		}
		defer rows.Close()
		for rows.Next() {
			var id, cID, teacherName, subjectName, title, description, dueDate string
			var createdAt time.Time
			if rows.Scan(&id, &cID, &teacherName, &subjectName, &title, &description, &dueDate, &createdAt) == nil {
				homework = append(homework, map[string]interface{}{
					"id":           id,
					"class_id":     cID,
					"teacher_name": teacherName,
					"subject_name": subjectName,
					"title":        title,
					"description":  description,
					"due_date":     dueDate,
					"created_at":   createdAt,
				})
			}
		}
	}()

	// 5. Academic study notes
	wg.Add(1)
	go func() {
		defer wg.Done()
		rows, err := h.db.Pool.Query(ctx, `
			SELECT n.id, n.school_id, n.class_id, n.teacher_id, COALESCE(u.full_name, 'Faculty'),
			       n.subject_name, n.title, n.chapter_name, n.file_url, n.file_type, n.created_at
			FROM academic_notes n
			LEFT JOIN users u ON u.id = n.teacher_id
			WHERE n.school_id = $1 AND n.class_id = $2
			ORDER BY n.created_at DESC
			LIMIT 50
		`, schoolID, classID)
		if err != nil {
			return
		}
		defer rows.Close()
		for rows.Next() {
			var n models.AcademicNote
			if rows.Scan(&n.ID, &n.SchoolID, &n.ClassID, &n.TeacherID, &n.TeacherName, &n.SubjectName, &n.Title, &n.ChapterName, &n.FileURL, &n.FileType, &n.CreatedAt) == nil {
				notes = append(notes, n)
			}
		}
	}()

	// 6. Classroom discussions / doubts
	wg.Add(1)
	go func() {
		defer wg.Done()
		rows, err := h.db.Pool.Query(ctx, `
			SELECT id, school_id, class_id, author_id, author_name, subject_name, topic_title, content, image_url, created_at
			FROM discussions
			WHERE school_id = $1 AND class_id = $2
			ORDER BY created_at DESC
			LIMIT 50
		`, schoolID, classID)
		if err != nil {
			return
		}
		defer rows.Close()
		for rows.Next() {
			var d models.Discussion
			var imageURL *string
			if rows.Scan(&d.ID, &d.SchoolID, &d.ClassID, &d.AuthorID, &d.AuthorName, &d.SubjectName, &d.TopicTitle, &d.Content, &imageURL, &d.CreatedAt) == nil {
				if imageURL != nil {
					d.ImageURL = *imageURL
				}
				discussions = append(discussions, d)
			}
		}
	}()

	wg.Wait()

	sendJSON(w, http.StatusOK, models.ApiResponse{
		Success: true,
		Data: map[string]interface{}{
			"class_id":           classID,
			"affected_class_ids": affectedClassIDs,
			"subject_names":      subjectNames,
			"exams":              exams,
			"students":           students,
			"homework":           homework,
			"notes":              notes,
			"discussions":        discussions,
		},
	})
}
