package handlers

import (
	"net/http"
)

// ServePrivacyPolicy serves the public Google Play compliant Privacy Policy page at GET /privacy-policy.
func ServePrivacyPolicy(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write([]byte(`<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Privacy Policy — EduBridge – School &amp; Learning App</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif; line-height: 1.65; color: #0f172a; background: #f8fafc; margin: 0; padding: 24px 16px; }
    .container { max-width: 820px; margin: 0 auto; background: #ffffff; border: 1px solid #e2e8f0; border-radius: 16px; padding: 32px; box-shadow: 0 2px 10px rgba(15,23,42,0.04); }
    h1 { color: #1e40af; margin-top: 0; font-size: 26px; }
    h2 { color: #0f172a; margin-top: 24px; font-size: 18px; border-bottom: 1px solid #e2e8f0; padding-bottom: 6px; }
    p, li { color: #334155; font-size: 15px; }
    .meta { color: #64748b; font-size: 13px; margin-bottom: 20px; }
    a { color: #1d4ed8; }
  </style>
</head>
<body>
  <div class="container">
    <h1>Privacy Policy</h1>
    <div class="meta"><strong>App:</strong> EduBridge – School &amp; Learning App (<code>com.edubridgetech.schoolapp</code>) &nbsp;|&nbsp; <strong>Developer:</strong> EduBridge Technologies &nbsp;|&nbsp; <strong>Effective Date:</strong> December 2026</div>

    <p>EduBridge Technologies ("we", "our", or "us") operates the <strong>EduBridge – School &amp; Learning App</strong> mobile application ("the App"), a multi-school communication, academic, and campus management platform for school administrators, teachers, parents, and students. This Privacy Policy explains how we collect, use, store, and protect information when you use the App.</p>

    <h2>1. Information We Collect</h2>
    <ul>
      <li><strong>Account &amp; Profile Details:</strong> Full name, mobile phone number, optional email address, school code, role (Student, Parent, Teacher, or School Admin), class, section, roll number, and parent contact details provided during registration or updated by the school.</li>
      <li><strong>Academic &amp; School Records:</strong> Attendance records, exam marks, report cards, homework assignments, study notes, leave applications, school notices, and classroom doubts/replies posted within your assigned school.</li>
      <li><strong>Photos &amp; Documents:</strong> Images or PDFs you voluntarily select from your camera or gallery to attach to notices, homework, study notes, leave requests, or doubts.</li>
      <li><strong>Location Data (Teachers/Staff Only):</strong> Approximate/precise GPS location is accessed <em>only</em> when a Teacher or Staff member taps Campus Check-In to verify presence within the school's designated 500-meter campus geofence. We do not track location in the background and never sell or share location data with third parties.</li>
      <li><strong>Device Notification Tokens:</strong> Firebase Cloud Messaging (FCM) topic subscriptions strictly scoped to your school ID so you receive official school notices and fee reminders.</li>
    </ul>

    <h2>2. How We Use Information</h2>
    <ul>
      <li>Authenticate users and strictly isolate each school's records from all other schools.</li>
      <li>Deliver real-time school notices, attendance updates, exam results, homework, fee structures, and fee payment reminders.</li>
      <li>Provide campus operations tools for school administrators and teachers (staff HR, leave approvals, student roster management).</li>
      <li>Maintain reliability, prevent unauthorized access, and automatically purge expired notices and temporary media.</li>
    </ul>

    <h2>3. Data Isolation, Storage &amp; Security</h2>
    <p>All data transmitted between the App and our servers is encrypted in transit using HTTPS/TLS. Data is hosted on Google Cloud Platform (Google Cloud Run, Cloud SQL, and Cloud Storage) with strict per-school isolation (<code>school_id</code>) and role-based access controls. We do <strong>not</strong> sell personal data and do <strong>not</strong> show third-party advertisements.</p>

    <h2>4. Data Retention &amp; Account Deletion</h2>
    <p>School notices automatically expire and are purged from our servers and cloud storage according to their scheduled expiry window (default 24 hours). Account and academic records are retained while the user remains active with their school. You may request deletion of your account and associated personal data at any time via our <a href="/delete-account">Account &amp; Data Deletion page</a> or by emailing <a href="mailto:polojuhrishikesh1@gmail.com">polojuhrishikesh1@gmail.com</a>.</p>

    <h2>5. Children's &amp; Student Privacy</h2>
    <p>Student accounts are issued and governed under each participating school's access code and verified by school administrators/teachers. Parents and school administrators can review, correct, or request deletion of student profile data at any time.</p>

    <h2>6. Contact Us</h2>
    <p>If you have any questions about this Privacy Policy or your data, contact EduBridge Technologies at:<br />
    <strong>Email:</strong> <a href="mailto:polojuhrishikesh1@gmail.com">polojuhrishikesh1@gmail.com</a></p>
  </div>
</body>
</html>`))
}

// ServeDeleteAccount serves the public Google Play compliant Account & Data Deletion page at GET /delete-account.
func ServeDeleteAccount(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write([]byte(`<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Account &amp; Data Deletion — EduBridge – School &amp; Learning App</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif; line-height: 1.65; color: #0f172a; background: #f8fafc; margin: 0; padding: 24px 16px; }
    .container { max-width: 760px; margin: 0 auto; background: #ffffff; border: 1px solid #e2e8f0; border-radius: 16px; padding: 32px; box-shadow: 0 2px 10px rgba(15,23,42,0.04); }
    h1 { color: #1e40af; margin-top: 0; font-size: 25px; }
    h2 { color: #0f172a; margin-top: 22px; font-size: 17px; }
    p, li { color: #334155; font-size: 15px; }
    .cta { display: inline-block; margin-top: 12px; background: #1e40af; color: #ffffff; text-decoration: none; font-weight: 600; padding: 12px 20px; border-radius: 10px; }
    .box { background: #f1f5f9; border-radius: 12px; padding: 16px; margin-top: 16px; }
  </style>
</head>
<body>
  <div class="container">
    <h1>Account &amp; Data Deletion Request</h1>
    <p><strong>App:</strong> EduBridge – School &amp; Learning App (<code>com.edubridgetech.schoolapp</code>)<br />
    <strong>Developer:</strong> EduBridge Technologies</p>

    <h2>How to Request Deletion of Your Account &amp; Data</h2>
    <p>To delete your EduBridge account and associated personal data, please send a deletion request from your registered email or include your details using the button below (or email us directly at <strong>polojuhrishikesh1@gmail.com</strong>):</p>

    <div class="box">
      <strong>Include the following details in your email:</strong>
      <ul>
        <li>Your Full Name &amp; Role (Student, Parent, Teacher, or Admin)</li>
        <li>School Name / School Code</li>
        <li>Registered Mobile Number</li>
      </ul>
      <a class="cta" href="mailto:polojuhrishikesh1@gmail.com?subject=EduBridge%20Account%20Deletion%20Request&amp;body=Please%20delete%20my%20EduBridge%20account%20and%20associated%20personal%20data.%0A%0AFull%20Name%3A%20%0ARole%20(Student%2FParent%2FTeacher%2FAdmin)%3A%20%0ASchool%20Code%3A%20%0ARegistered%20Mobile%20Number%3A%20">Request Account Deletion via Email</a>
    </div>

    <h2>What Data Will Be Deleted</h2>
    <ul>
      <li>Your user account profile (name, mobile number, email address, home address, and credentials).</li>
      <li>Associated personal uploads, leave requests, and notification topic subscriptions.</li>
    </ul>

    <h2>Processing Time &amp; Retention</h2>
    <p>Verified deletion requests are completed within <strong>7 business days</strong>. Official academic records mandated by your enrolled school (such as finalized term exam registers) may be anonymized or retained solely under your school's statutory record-keeping obligations upon school confirmation.</p>

    <p style="margin-top:24px;"><a href="/privacy-policy">View Full Privacy Policy</a></p>
  </div>
</body>
</html>`))
}
