-- ============================================================================
-- GENESIS SCHOOL BEERAMGUDA — COMPLETE LIVELY DEMO SEED SCRIPT
-- Run once in Google Cloud SQL Studio (Database: postgres, Instance: genesis-school-db-v2)
--
-- DEMO LOGIN CREDENTIALS (School Code: GENESIS | Password for ALL: Demo@123)
--   • Admin:    9848000001  (Secret Code: GEN-ADM-2026) — Dr. Suresh Kumar (Principal)
--   • Teacher:  9848100001  (Secret Code: GEN-TCH-2026) — Mrs. Lakshmi Narayanan (Mathematics)
--   • Teacher:  9848100002  (Secret Code: GEN-TCH-2026) — Mr. Rajeshwar Rao (Science)
--   • Student:  9849080101  (Secret Code: GEN-STU-2026) — Aarav Sharma (Class 8 – Section A, Roll 01)
--   • Student:  9849080102  (Secret Code: GEN-STU-2026) — Ananya Reddy (Class 8 – Section A, Roll 02)
--   • Student:  9849080301  (Secret Code: GEN-STU-2026) — Vivaan Nair (Class 8 – Section C, Roll 01)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

DO $$
DECLARE
    v_school_id UUID := '00000000-0000-0000-0000-000000000001';
    v_pw_hash   TEXT := crypt('Demo@123', gen_salt('bf', 10));
    v_admin_id  UUID;
    v_cls_num   INT;
    v_sec       TEXT;
    v_cls_id    UUID;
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
    v_grade     TEXT;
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
    -- 1. Keep ONLY 3 Sections (A, B, C) for Genesis School (remove D, E)
    DELETE FROM classes
    WHERE school_id = v_school_id
      AND UPPER(section) NOT IN ('A', 'B', 'C');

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

    SELECT id INTO v_admin_id FROM users WHERE school_id = v_school_id AND phone = '+91 9848000001' LIMIT 1;

    -- 4. Seed 10 Realistic Teachers (users + staff_profiles + 5 days attendance + 3 leaves)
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

        INSERT INTO staff_profiles (id, school_id, staff_code, full_name, role_title, department, phone, email, subjects, attendance_status)
        VALUES (
            v_t_id, v_school_id, 'EMP-2026-' || LPAD(v_t_idx::text, 2, '0'),
            v_t_names[v_t_idx], 'Teacher / Staff', v_t_subjs[v_t_idx],
            v_t_phone, 'teacher' || v_t_idx || '@genesisschool.edu.in', v_t_subjs[v_t_idx],
            CASE WHEN v_t_idx = 10 THEN 'Absent' ELSE 'Present' END
        ) ON CONFLICT (id) DO NOTHING;

        FOR v_day_off IN 0..4 LOOP
            v_att_date := CURRENT_DATE - v_day_off;
            INSERT INTO staff_attendance (school_id, staff_id, staff_name, date, status, check_in_time, check_out_time)
            VALUES (
                v_school_id, v_t_id, v_t_names[v_t_idx], v_att_date,
                CASE WHEN (v_t_idx = 10 AND v_day_off = 0) THEN 'Absent' ELSE 'Present' END,
                CASE WHEN (v_t_idx = 10 AND v_day_off = 0) THEN '' ELSE '08:25 AM' END,
                CASE WHEN v_day_off = 0 THEN '' ELSE '04:05 PM' END
            ) ON CONFLICT (school_id, staff_id, date) DO NOTHING;
        END LOOP;
    END LOOP;

    -- 3 Realistic Staff Leaves for Admin Approvals demo
    IF NOT EXISTS (SELECT 1 FROM staff_leaves WHERE school_id = v_school_id AND staff_id = 'tch-gen-03') THEN
        INSERT INTO staff_leaves (school_id, staff_id, staff_name, leave_type, from_date, to_date, days, reason, status)
        VALUES
            (v_school_id, 'tch-gen-03', 'Ms. Priya Deshmukh', 'Casual Leave', (CURRENT_DATE + 2)::text, (CURRENT_DATE + 3)::text, 2, 'Family function in Vijayawada', 'Pending'),
            (v_school_id, 'tch-gen-07', 'Ms. Sunitha Menon', 'Sick Leave', (CURRENT_DATE + 1)::text, (CURRENT_DATE + 1)::text, 1, 'Dental appointment', 'Pending'),
            (v_school_id, 'tch-gen-02', 'Mr. Rajeshwar Rao', 'Casual Leave', (CURRENT_DATE - 3)::text, (CURRENT_DATE - 2)::text, 2, 'Personal work', 'Approved');
    END IF;

    -- 5. Seed 20 Students per Section (Class 1–10 × Sections A, B, C) + Attendance + Exam Marks
    FOR v_cls_num IN 1..10 LOOP
        FOREACH v_sec IN ARRAY ARRAY['A', 'B', 'C'] LOOP
            SELECT id INTO v_cls_id
            FROM classes
            WHERE school_id = v_school_id AND name = ('Class ' || v_cls_num) AND UPPER(section) = v_sec
            LIMIT 1;

            IF v_cls_id IS NOT NULL THEN
                SELECT id INTO v_exam_id
                FROM exams
                WHERE school_id = v_school_id AND class_id = v_cls_id::text AND title = 'Unit Test 1'
                LIMIT 1;

                IF v_exam_id IS NULL THEN
                    INSERT INTO exams (school_id, title, term, academic_year, class_id)
                    VALUES (v_school_id, 'Unit Test 1', 'Term 1', '2026-2027', v_cls_id::text)
                    RETURNING id INTO v_exam_id;
                END IF;

                FOR v_stu_idx IN 1..20 LOOP
                    v_roll := LPAD(v_stu_idx::text, 2, '0');
                    v_stu_name := v_first_names[v_stu_idx] || ' ' || v_last_names[((v_stu_idx + v_cls_num) % 20) + 1];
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

                    IF v_stu_id IS NOT NULL THEN
                        FOR v_day_off IN 0..2 LOOP
                            v_att_date := CURRENT_DATE - v_day_off;
                            v_status := CASE WHEN ((v_stu_idx + v_day_off) % 10 = 0) THEN 'ABSENT' ELSE 'PRESENT' END;
                            INSERT INTO attendance_records (school_id, class_id, student_id, date, status)
                            VALUES (v_school_id, v_cls_id::text, v_stu_id, v_att_date, v_status)
                            ON CONFLICT (school_id, student_id, date) DO NOTHING;
                        END LOOP;

                        IF v_exam_id IS NOT NULL AND v_cls_num IN (8, 9, 10) THEN
                            FOREACH v_subj IN ARRAY ARRAY['English','Hindi','Mathematics','Science','Social Science'] LOOP
                                v_marks := 58 + ((v_stu_idx * 7 + LENGTH(v_subj) * 3) % 41);
                                v_grade := CASE
                                    WHEN v_marks >= 91 THEN 'A1'
                                    WHEN v_marks >= 81 THEN 'A2'
                                    WHEN v_marks >= 71 THEN 'B1'
                                    ELSE 'B2'
                                END;
                                INSERT INTO exam_marks (school_id, exam_id, student_id, subject_name, marks_obtained, max_marks, grade, is_approved)
                                VALUES (v_school_id, v_exam_id, v_stu_id, v_subj, v_marks, 100, v_grade, true)
                                ON CONFLICT (exam_id, student_id, subject_name) DO NOTHING;
                            END LOOP;
                        END IF;
                    END IF;
                END LOOP;
            END IF;
        END LOOP;
    END LOOP;

    -- 6. Lively School Notices
    IF v_admin_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM posts WHERE school_id = v_school_id AND title LIKE 'Annual Sports Day%') THEN
        INSERT INTO posts (school_id, author_id, title, content, category, target_type, is_pinned)
        VALUES
            (v_school_id, v_admin_id, 'Annual Sports Day 2026 – Registrations Open!', 'Dear Parents, Annual Sports Day will be held next Saturday at the main campus ground. Students can register with their PT teachers by Wednesday.', 'CIRCULAR', 'ALL', true),
            (v_school_id, v_admin_id, 'Parent-Teacher Meeting (PTM) – Unit Test 1', 'Unit Test 1 Report Cards are now published in the app. PTM is scheduled this Saturday from 9:30 AM to 1:00 PM in respective classrooms.', 'CIRCULAR', 'ALL', false),
            (v_school_id, v_admin_id, 'Term 2 Fee Payment Reminder', 'Gentle reminder to complete Term 2 tuition fees before the 25th of this month. Kindly ignore if already paid.', 'CIRCULAR', 'ALL', false),
            (v_school_id, v_admin_id, 'Inter-School Science & Robotics Exhibition', 'Congratulations to our Class 8 & 9 students selected for the District Science Fair! Project models must be submitted by Friday.', 'CIRCULAR', 'ALL', false);
    END IF;

    -- 7. Fee Structures (School-Isolated)
    INSERT INTO school_fee_structures (school_id, class_name, academic_year, tuition_fee, exam_fee, activity_fee, terms_count, notes)
    VALUES
        (v_school_id, 'Class 1 to Class 5', '2026-27', 10500, 1200, 800, 3, '10% sibling discount applicable on tuition fee.'),
        (v_school_id, 'Class 6 to Class 8', '2026-27', 12500, 1500, 1000, 3, 'Includes Smart Class, Science Lab & Robotics Club.'),
        (v_school_id, 'Class 9 to Class 10', '2026-27', 14500, 2000, 1000, 3, 'Includes Board Exam Revision & IIT/NEET Foundation.')
    ON CONFLICT (school_id, class_name, academic_year) DO NOTHING;

    -- 8. Home Program & Admissions Banners
    IF NOT EXISTS (SELECT 1 FROM school_program_banners WHERE school_id = v_school_id AND title LIKE 'Admissions Open%') THEN
        INSERT INTO school_program_banners (school_id, category, badge_text, title, subtitle, description, fee_text, schedule_text, target_classes, cta_label, duration_days, expires_at)
        VALUES
            (v_school_id, 'ADMISSIONS', 'ADMISSIONS OPEN', 'Admissions Open 2026–27', 'Nursery to Class 10 • Refer Friends & Neighbours', 'Admissions are now open for AY 2026–27! Share our school brochure on WhatsApp or refer a neighbour directly from the app.', 'Priority Seat Allocation', 'Mon–Sat • 9 AM – 4 PM', 'All Classes', 'Refer & Share', 30, NOW() + INTERVAL '30 days'),
            (v_school_id, 'COURSE', 'NEW COURSE', 'IIT & Olympiad Foundation Batch', 'Special Weekend Coaching for Class 6–10', 'Build strong conceptual mastery in Maths, Physics & Logical Reasoning with our experienced IIT faculty.', '₹1,500 / month', 'Sat & Sun • 9 AM – 12 PM', 'Class 6–10', 'Join Now', 20, NOW() + INTERVAL '20 days'),
            (v_school_id, 'SPORTS', 'SPORTS', 'Karate & Athletics Academy', 'After-School Fitness & Self-Defense', 'Certified black-belt trainers & athletics coaches right inside our campus.', '₹800 / month', 'Mon, Wed, Fri • 4 PM – 5:30 PM', 'All Classes', 'Join Now', 15, NOW() + INTERVAL '15 days');
    END IF;

    -- 9. Upcoming School Holidays
    IF NOT EXISTS (SELECT 1 FROM school_holidays WHERE school_id = v_school_id AND title = 'Republic Day') THEN
        INSERT INTO school_holidays (school_id, title, date_iso, description)
        VALUES
            (v_school_id, 'Republic Day', '2027-01-26', 'Flag hoisting at 8:30 AM followed by cultural program.'),
            (v_school_id, 'Sankranti Vacation', '2027-01-13', 'Festive holidays from Jan 13 to Jan 16.'),
            (v_school_id, 'Maha Shivaratri', '2027-03-06', 'Public holiday — school remains closed.');
    END IF;

    -- 10. Sibling Leads for Admin Demo
    IF NOT EXISTS (SELECT 1 FROM siblings_submissions WHERE school_id = v_school_id AND student_id = 'GEN-8A-01') THEN
        INSERT INTO siblings_submissions (school_id, student_id, student_name, class_name, parent_name, parent_phone, has_siblings, siblings, status)
        VALUES
            (v_school_id, 'GEN-8A-01', 'Aarav Sharma', 'Class 8 – Section A', 'Ramesh Sharma', '+91 9849080101', true, '[{"name":"Aadhya Sharma","age":"5","target_class":"Class 1","current_school":"Little Stars Preschool"}]'::jsonb, 'PENDING'),
            (v_school_id, 'GEN-8A-02', 'Ananya Reddy', 'Class 8 – Section A', 'Srinivas Reddy', '+91 9849080102', true, '[{"name":"Rithvik Reddy","age":"7","target_class":"Class 3","current_school":"Sunshine Public School"}]'::jsonb, 'CONTACTED');
    END IF;

    -- 11. Class 8 Section A — Demo Doubts & Verified Teacher Discussions
    DECLARE
        v_cls_8a UUID;
        v_stu_1  UUID;
        v_stu_2  UUID;
        v_stu_3  UUID;
        v_tch_1  UUID;
        v_tch_2  UUID;
        v_d1     UUID;
        v_d2     UUID;
        v_d3     UUID;
        v_d4     UUID;
    BEGIN
        SELECT id INTO v_cls_8a FROM classes WHERE school_id = v_school_id AND name = 'Class 8' AND section = 'A' LIMIT 1;
        SELECT id INTO v_stu_1  FROM users   WHERE school_id = v_school_id AND phone = '9849080101' LIMIT 1;
        SELECT id INTO v_stu_2  FROM users   WHERE school_id = v_school_id AND phone = '9849080102' LIMIT 1;
        SELECT id INTO v_stu_3  FROM users   WHERE school_id = v_school_id AND phone = '9849080103' LIMIT 1;
        SELECT id INTO v_tch_1  FROM users   WHERE school_id = v_school_id AND phone = '9848100001' LIMIT 1;
        SELECT id INTO v_tch_2  FROM users   WHERE school_id = v_school_id AND phone = '9848100002' LIMIT 1;

        IF v_cls_8a IS NOT NULL AND v_stu_1 IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM discussions WHERE school_id = v_school_id AND class_id = v_cls_8a::text
        ) THEN
            INSERT INTO discussions (school_id, class_id, author_id, author_name, subject_name, topic_title, content, created_at)
            VALUES (v_school_id, v_cls_8a::text, v_stu_1, 'Aarav Sharma', 'Mathematics', 'How to solve linear equations with variables on both sides?',
                    'Ma''am, in Exercise 2.3 Q4: 3x + 5 = 2x + 12, should we move 2x to the left first or 5 to the right? I get confused with signs.', NOW() - INTERVAL '6 hours')
            RETURNING id INTO v_d1;

            INSERT INTO discussions (school_id, class_id, author_id, author_name, subject_name, topic_title, content, created_at)
            VALUES (v_school_id, v_cls_8a::text, COALESCE(v_stu_2, v_stu_1), 'Ananya Reddy', 'Science', 'Difference between Plant Cell and Animal Cell for Unit Test',
                    'Sir, for the 5-mark diagram question in Science, how many key differences should we write along with the neat labelled diagram?', NOW() - INTERVAL '14 hours')
            RETURNING id INTO v_d2;

            INSERT INTO discussions (school_id, class_id, author_id, author_name, subject_name, topic_title, content, created_at)
            VALUES (v_school_id, v_cls_8a::text, COALESCE(v_stu_3, v_stu_1), 'Vivaan Nair', 'Computer', 'Difference between for loop and while loop in Python',
                    'When should we use a for loop instead of a while loop? Can someone share a simple example?', NOW() - INTERVAL '1 day')
            RETURNING id INTO v_d3;

            INSERT INTO discussions (school_id, class_id, author_id, author_name, subject_name, topic_title, content, created_at)
            VALUES (v_school_id, v_cls_8a::text, v_stu_1, 'Aarav Sharma', 'English', 'Active to Passive Voice rule for Present Continuous tense',
                    'How do we convert "She is writing a letter" into passive voice? Do we always use "being"?', NOW() - INTERVAL '2 days')
            RETURNING id INTO v_d4;

            -- Verified Teacher & Peer Replies
            IF v_tch_1 IS NOT NULL THEN
                INSERT INTO discussion_replies (discussion_id, school_id, author_id, author_name, content, is_verified, created_at)
                VALUES
                    (v_d1, v_school_id, v_tch_1, 'Mrs. Lakshmi Narayanan (Maths)', 'Great question Aarav! Always group variables on the left and constants on the right: 3x - 2x = 12 - 5 => x = 7. Remember: when a term crosses "=" its sign flips!', true, NOW() - INTERVAL '5 hours'),
                    (v_d1, v_school_id, COALESCE(v_stu_2, v_stu_1), 'Ananya Reddy', 'Thank you Ma''am! That sign-flip rule made Q5 and Q6 super easy too.', false, NOW() - INTERVAL '4 hours');
            END IF;

            IF v_tch_2 IS NOT NULL THEN
                INSERT INTO discussion_replies (discussion_id, school_id, author_id, author_name, content, is_verified, created_at)
                VALUES
                    (v_d2, v_school_id, v_tch_2, 'Mr. Rajeshwar Rao (Science)', 'Write 4 clear points in a table: Cell Wall, Chloroplasts, Vacuole size, and Shape + draw both diagrams neatly with pencil labels for full 5 marks.', true, NOW() - INTERVAL '12 hours'),
                    (v_d3, v_school_id, v_tch_2, 'Mr. Rajeshwar Rao (Science)', 'Use a for loop when you know the exact count (e.g. for i in range(1, 11):), and a while loop when looping until a condition becomes false!', true, NOW() - INTERVAL '20 hours'),
                    (v_d4, v_school_id, COALESCE(v_tch_1, v_tch_2), 'Mrs. Lakshmi Narayanan (Maths)', 'Yes! For Present Continuous passive use: is/am/are + being + V3. So "She is writing a letter" becomes "A letter is being written by her."', true, NOW() - INTERVAL '1 day');
            END IF;
        END IF;
    END;

END $$;
