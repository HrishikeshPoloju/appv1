-- ============================================================================
-- GENESIS SCHOOL BEERAMGUDA — COMPLETE LIVELY DEMO SEED SCRIPT
-- Run once in Google Cloud SQL Studio (Database: postgres, Instance: genesis-school-db-v2)
--
-- DEMO LOGIN CREDENTIALS (School Code: GENESIS | Password for ALL: Demo@123)
--   • Admin:    +91 9848000001  (Secret Code: GEN-ADM-2026)
--   • Teacher:  +91 9848100001  (Secret Code: GEN-TCH-2026) — Mrs. Lakshmi Narayanan (Mathematics)
--   • Teacher:  +91 9848100002  (Secret Code: GEN-TCH-2026) — Mr. Rajeshwar Rao (Science)
--   • Student:  +91 9849080101  (Secret Code: GEN-STU-2026) — Aarav Sharma (Class 8 – Section A, Roll 01)
--   • Student:  +91 9849080102  (Secret Code: GEN-STU-2026) — Ananya Reddy (Class 8 – Section A, Roll 02)
--   • Student:  +91 9849080301  (Secret Code: GEN-STU-2026) — Vivaan Nair (Class 8 – Section C, Roll 01)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

DO $$
DECLARE
    v_school_id UUID := '00000000-0000-0000-0000-000000000001';
    v_pw_hash   TEXT := crypt('Demo@123', gen_salt('bf', 10));
    v_cls_num   INT;
    v_sec       TEXT;
    v_cls_id    UUID;
    v_cls_key   TEXT;
    v_stu_idx   INT;
    v_stu_id    UUID;
    v_stu_name  TEXT;
    v_phone     TEXT;
    v_roll      TEXT;
    v_day_off   INT;
    v_att_date  DATE;
    v_status    TEXT;
    v_exam_id   UUID;
    v_subj      TEXT;
    v_marks     INT;
    v_first_names TEXT[] := ARRAY[
        'Aarav','Ananya','Vivaan','Diya','Aditya','Saanvi','Vihaan','Ishita','Arjun','Kavya',
        'Reyansh','Meera','Sai','Riya','Krishna','Nitya','Rohan','Sneha','Karthik','Tanvi'
    ];
    v_last_names TEXT[] := ARRAY[
        'Sharma','Reddy','Nair','Patel','Kulkarni','Iyer','Rao','Verma','Gupta','Mehta',
        'Choudhary','Desai','Joshi','Menon','Bhat','Agarwal','Varma','Prasad','Naidu','Srinivas'
    ];
    v_subjects TEXT[] := ARRAY[
        'English','Telugu','Hindi','Mathematics','Science','Social Science','Computer'
    ];
BEGIN
    -- 1. Keep ONLY 3 Sections (A, B, C) for Genesis School (remove D, E)
    DELETE FROM classes
    WHERE school_id = v_school_id
      AND UPPER(section) NOT IN ('A', 'B', 'C');

    -- Ensure Class 1 to Class 10 each have Sections A, B, C
    FOR v_cls_num IN 1..10 LOOP
        FOREACH v_sec IN ARRAY ARRAY['A', 'B', 'C'] LOOP
            INSERT INTO classes (school_id, name, section)
            VALUES (v_school_id, 'Class ' || v_cls_num, v_sec)
            ON CONFLICT DO NOTHING;
        END LOOP;
    END LOOP;

    -- 2. Seed Subjects for every Genesis class
    FOR v_cls_id IN
        SELECT id FROM classes WHERE school_id = v_school_id
    LOOP
        FOREACH v_subj IN ARRAY v_subjects LOOP
            INSERT INTO class_subjects (school_id, class_id, subject_name)
            VALUES (v_school_id, v_cls_id::text, v_subj)
            ON CONFLICT DO NOTHING;
        END LOOP;
    END LOOP;

    -- 3. Seed 1 Demo Admin
    INSERT INTO users (school_id, full_name, phone, email, password_hash, role, designation, verification_status, is_active)
    VALUES (v_school_id, 'Dr. Suresh Kumar (Principal)', '+91 9848000001', 'principal@genesisschool.edu.in', v_pw_hash, 'ADMIN', 'Principal', 'VERIFIED', true)
    ON CONFLICT DO NOTHING;

    -- 4. Seed 10 Realistic Teachers (users + staff_profiles + 5 days attendance)
    DECLARE
        v_t_names TEXT[] := ARRAY[
            'Mrs. Lakshmi Narayanan','Mr. Rajeshwar Rao','Ms. Priya Deshmukh','Mr. Venkat Subramanian','Mrs. Kavitha Reddy',
            'Mr. Arvind Kulkarni','Ms. Sunitha Menon','Mr. Prakash Sharma','Mrs. Deepika Joshi','Mr. Harish Naidu'
        ];
        v_t_subjs TEXT[] := ARRAY[
            'Mathematics','Science','English','Social Science','Telugu',
            'Hindi','Computer','Mathematics','Science','English'
        ];
        v_t_idx INT;
        v_t_phone TEXT;
        v_t_id TEXT;
    BEGIN
        FOR v_t_idx IN 1..10 LOOP
            v_t_phone := '+91 98481000' || LPAD(v_t_idx::text, 2, '0');
            v_t_id := 'tch-gen-' || LPAD(v_t_idx::text, 2, '0');

            INSERT INTO users (school_id, full_name, phone, email, password_hash, role, department, designation, employee_id, verification_status, is_active)
            VALUES (
                v_school_id, v_t_names[v_t_idx], v_t_phone,
                'teacher' || v_t_idx || '@genesisschool.edu.in',
                v_pw_hash, 'TEACHER', v_t_subjs[v_t_idx], 'Teacher / Staff', 'EMP-2026-' || LPAD(v_t_idx::text, 2, '0'),
                'VERIFIED', true
            ) ON CONFLICT DO NOTHING;

            INSERT INTO staff_profiles (id, school_id, name, designation, department, employee_id, phone, email, subjects, attendance_status)
            VALUES (
                v_t_id, v_school_id, v_t_names[v_t_idx], 'Teacher / Staff', v_t_subjs[v_t_idx],
                'EMP-2026-' || LPAD(v_t_idx::text, 2, '0'), v_t_phone,
                'teacher' || v_t_idx || '@genesisschool.edu.in', v_t_subjs[v_t_idx],
                CASE WHEN v_t_idx = 10 THEN 'Absent' ELSE 'Present' END
            ) ON CONFLICT (id) DO NOTHING;

            -- 5 days of staff attendance
            FOR v_day_off IN 0..4 LOOP
                v_att_date := CURRENT_DATE - v_day_off;
                INSERT INTO staff_attendance (school_id, staff_id, staff_name, attendance_date, status, check_in_time, check_out_time)
                VALUES (
                    v_school_id, v_t_id, v_t_names[v_t_idx], v_att_date,
                    CASE WHEN (v_t_idx = 10 AND v_day_off = 0) THEN 'Absent' ELSE 'Present' END,
                    CASE WHEN (v_t_idx = 10 AND v_day_off = 0) THEN '' ELSE '08:25 AM' END,
                    CASE WHEN v_day_off = 0 THEN '' ELSE '04:05 PM' END
                ) ON CONFLICT DO NOTHING;
            END LOOP;
        END LOOP;

        -- 3 Realistic Staff Leaves for Admin Approvals demo
        INSERT INTO staff_leaves (id, school_id, staff_id, staff_name, leave_type, from_date, to_date, days, reason, status)
        VALUES
            ('slv-demo-1', v_school_id, 'tch-gen-03', 'Ms. Priya Deshmukh', 'Casual Leave', (CURRENT_DATE + 2)::text, (CURRENT_DATE + 3)::text, 2, 'Family function in Vijayawada', 'Pending'),
            ('slv-demo-2', v_school_id, 'tch-gen-07', 'Ms. Sunitha Menon', 'Sick Leave', (CURRENT_DATE + 1)::text, (CURRENT_DATE + 1)::text, 1, 'Dental appointment', 'Pending'),
            ('slv-demo-3', v_school_id, 'tch-gen-02', 'Mr. Rajeshwar Rao', 'Casual Leave', (CURRENT_DATE - 3)::text, (CURRENT_DATE - 2)::text, 2, 'Personal work', 'Approved')
        ON CONFLICT (id) DO NOTHING;
    END;

    -- 5. Seed 20 Students per Section (Class 1–10 × Sections A, B, C) + Attendance + Exam Marks
    FOR v_cls_num IN 1..10 LOOP
        FOREACH v_sec IN ARRAY ARRAY['A', 'B', 'C'] LOOP
            SELECT id INTO v_cls_id
            FROM classes
            WHERE school_id = v_school_id AND name = ('Class ' || v_cls_num) AND UPPER(section) = v_sec
            LIMIT 1;

            IF v_cls_id IS NOT NULL THEN
                v_cls_key := 'class-' || v_cls_num || '-' || LOWER(v_sec);

                -- Create Unit Test 1 Exam for this class
                INSERT INTO exams (school_id, class_id, name, academic_year, status)
                VALUES (v_school_id, v_cls_id::text, 'Unit Test 1', '2026-27', 'PUBLISHED')
                ON CONFLICT DO NOTHING;

                SELECT id INTO v_exam_id
                FROM exams
                WHERE school_id = v_school_id AND class_id = v_cls_id::text AND name = 'Unit Test 1'
                LIMIT 1;

                FOR v_stu_idx IN 1..20 LOOP
                    v_roll := LPAD(v_stu_idx::text, 2, '0');
                    v_stu_name := v_first_names[v_stu_idx] || ' ' || v_last_names[((v_stu_idx + v_cls_num) % 20) + 1];
                    -- Deterministic 10-digit demo phone: 9849 + class(2) + sec(01/02/03) + roll(2)
                    v_phone := '+91 9849' || LPAD(v_cls_num::text, 2, '0') ||
                               CASE v_sec WHEN 'A' THEN '01' WHEN 'B' THEN '02' ELSE '03' END || v_roll;

                    INSERT INTO users (
                        school_id, full_name, phone, parent_phone, email, password_hash, role,
                        class_id, class_name, section, roll_no, student_code,
                        verification_status, is_active
                    ) VALUES (
                        v_school_id, v_stu_name, v_phone, v_phone,
                        'student_' || v_cls_num || LOWER(v_sec) || v_roll || '@genesisschool.edu.in',
                        v_pw_hash, 'STUDENT',
                        v_cls_id::text, 'Class ' || v_cls_num, v_sec, v_roll,
                        'GEN-' || v_cls_num || v_sec || '-' || v_roll,
                        'VERIFIED', true
                    ) ON CONFLICT DO NOTHING;

                    SELECT id INTO v_stu_id FROM users WHERE school_id = v_school_id AND phone = v_phone LIMIT 1;

                    -- Seed Attendance for today & past 4 days (Class 8 & 10 fully populated + today for all)
                    IF v_stu_id IS NOT NULL THEN
                        FOR v_day_off IN 0..2 LOOP
                            v_att_date := CURRENT_DATE - v_day_off;
                            v_status := CASE WHEN ((v_stu_idx + v_day_off) % 10 = 0) THEN 'Absent' ELSE 'Present' END;
                            INSERT INTO attendance_records (school_id, class_id, student_id, attendance_date, status)
                            VALUES (v_school_id, v_cls_id::text, v_stu_id, v_att_date, v_status)
                            ON CONFLICT DO NOTHING;
                        END LOOP;

                        -- Seed Exam Marks for Class 8 & Class 10 (fast & rich demo)
                        IF v_exam_id IS NOT NULL AND v_cls_num IN (8, 9, 10) THEN
                            FOREACH v_subj IN ARRAY ARRAY['English','Hindi','Mathematics','Science','Social Science'] LOOP
                                v_marks := 58 + ((v_stu_idx * 7 + LENGTH(v_subj) * 3) % 41);
                                INSERT INTO exam_marks (school_id, exam_id, class_id, student_id, subject_name, marks_obtained, max_marks, is_approved)
                                VALUES (v_school_id, v_exam_id, v_cls_id::text, v_stu_id, v_subj, v_marks, 100, true)
                                ON CONFLICT DO NOTHING;
                            END LOOP;
                        END IF;
                    END IF;
                END LOOP;
            END IF;
        END LOOP;
    END LOOP;

    -- 6. Lively School Notices
    INSERT INTO posts (school_id, title, content, category, author_name, target_audience)
    VALUES
        (v_school_id, 'Annual Sports Day 2026 – Registrations Open!', 'Dear Parents, Annual Sports Day will be held next Saturday at the main campus ground. Students can register with their PT teachers by Wednesday.', 'EVENT', 'Dr. Suresh Kumar (Principal)', 'Entire School'),
        (v_school_id, 'Parent-Teacher Meeting (PTM) – Unit Test 1', 'Unit Test 1 Report Cards are now published in the app. PTM is scheduled this Saturday from 9:30 AM to 1:00 PM in respective classrooms.', 'ACADEMIC', 'Dr. Suresh Kumar (Principal)', 'Entire School'),
        (v_school_id, 'Term 2 Fee Payment Reminder', 'Gentle reminder to complete Term 2 tuition fees before the 25th of this month. Kindly ignore if already paid.', 'FEES', 'Accounts Office', 'Entire School'),
        (v_school_id, 'Inter-School Science & Robotics Exhibition', 'Congratulations to our Class 8 & 9 students selected for the District Science Fair! Project models must be submitted by Friday.', 'ANNOUNCEMENT', 'Mrs. Lakshmi Narayanan', 'Entire School')
    ON CONFLICT DO NOTHING;

    -- 7. Fee Structures (School-Isolated)
    INSERT INTO school_fee_structures (school_id, class_name, academic_year, tuition_fee, exam_fee, activity_fee, terms_count, notes)
    VALUES
        (v_school_id, 'Class 1 to Class 5', '2026-27', 10500, 1200, 800, 3, '10% sibling discount applicable on tuition fee.'),
        (v_school_id, 'Class 6 to Class 8', '2026-27', 12500, 1500, 1000, 3, 'Includes Smart Class, Science Lab & Robotics Club.'),
        (v_school_id, 'Class 9 to Class 10', '2026-27', 14500, 2000, 1000, 3, 'Includes Board Exam Revision & IIT/NEET Foundation.')
    ON CONFLICT DO NOTHING;

    -- 8. Home Program & Admissions Banners
    INSERT INTO school_program_banners (school_id, title, subtitle, description, category, target_audience, fee_info, timings, duration_days, expires_at)
    VALUES
        (v_school_id, 'Admissions Open 2026–27', 'Nursery to Class 10 • Refer Friends & Neighbours', 'Admissions are now open for AY 2026–27! Share our school brochure on WhatsApp or refer a neighbour directly from the app.', 'ADMISSIONS', 'All School', 'Priority Seat Allocation', 'Mon–Sat • 9 AM – 4 PM', 30, NOW() + INTERVAL '30 days'),
        (v_school_id, 'IIT & Olympiad Foundation Batch', 'Special Weekend Coaching for Class 6–10', 'Build strong conceptual mastery in Maths, Physics & Logical Reasoning with our experienced IIT faculty.', 'COURSE', 'Class 6–10', '₹1,500 / month', 'Sat & Sun • 9 AM – 12 PM', 20, NOW() + INTERVAL '20 days'),
        (v_school_id, 'Karate & Athletics Academy', 'After-School Fitness & Self-Defense', 'Certified black-belt trainers & athletics coaches right inside our campus.', 'SPORTS', 'All School', '₹800 / month', 'Mon, Wed, Fri • 4 PM – 5:30 PM', 15, NOW() + INTERVAL '15 days')
    ON CONFLICT DO NOTHING;

    -- 9. Upcoming School Holidays
    INSERT INTO school_holidays (school_id, title, holiday_date, description)
    VALUES
        (v_school_id, 'Republic Day', '2027-01-26', 'Flag hoisting at 8:30 AM followed by cultural program.'),
        (v_school_id, 'Sankranti Vacation', '2027-01-13', 'Festive holidays from Jan 13 to Jan 16.'),
        (v_school_id, 'Maha Shivaratri', '2027-03-06', 'Public holiday — school remains closed.')
    ON CONFLICT DO NOTHING;

    -- 10. Sibling Leads for Admin Demo
    INSERT INTO siblings_submissions (school_id, parent_name, parent_phone, sibling_name, sibling_age, current_school, target_class, status)
    VALUES
        (v_school_id, 'Ramesh Sharma', '+91 9849080101', 'Aadhya Sharma', '5 yrs', 'Little Stars Preschool', 'Class 1', 'New'),
        (v_school_id, 'Srinivas Reddy', '+91 9849080102', 'Rithvik Reddy', '7 yrs', 'Sunshine Public School', 'Class 3', 'Contacted')
    ON CONFLICT DO NOTHING;

END $$;
