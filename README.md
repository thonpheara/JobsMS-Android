# JobHub — Job Management System (Android App)

A native Android mobile application for managing **Job Opportunities & Recruitment**, built with **Java (JDK 11)** and **Material Design 3**. **JobHub** connects 100% with the **Laravel 12 RESTful API** backend (backed by **MySQL RDBMS** and **Laravel Sanctum**) to serve both **Job Seekers / Students** and **Employer Companies**.

> 🔗 **Web Application & REST API Repository**: [thonpheara/JobsMS](https://github.com/thonpheara/JobsMS)

---

## ✨ Key Features

### 🚀 Launch, Onboarding & Authentication
- **Branded Full-Emerald Splash (`SplashActivity`)**: Adaptive emerald launcher icon, seamless Android 12+ (`values-v31`) splash theme, spring scale entrance animation, and real-time Sanctum token validation via `GET /api/auth/me` (auto-routing to Dashboard, Onboarding, or Login on token revocation).
- **Minimalist 3-Slide Onboarding (`OnboardingActivity`)**: First-launch `ViewPager2` flow with custom emerald-themed editorial illustrations (`Discover Verified Jobs`, `Smart Hiring Made Simple`, `Make Connections`), dot indicators, `Skip` / `Next` / `Get Started` flow directly into Sign In.
- **Role-Aware Auth & Account Recovery**:
  - **Sign In (`LoginActivity`)**: Email address validation, **Remember Me** persistence, inline button loader (`ButtonLoader`), live `429` rate-limit countdown timer (`retry_after`), and `401`/`403`/`422` server error parsing.
  - **Create Account (`RegisterActivity`)**: Role-aware `Student` / `Company` toggle (adds required `contact_person`, `Work Email Address`, and admin verification notice for companies), live password strength bar, and confirm-password match feedback.
  - **Continue with Google (`GoogleAuthHelper`, `GoogleCompleteBottomSheet`)**: Native **AndroidX Credential Manager** + **Google ID** sign-in on both `LoginActivity` and `RegisterActivity` verified via `POST /api/auth/google`. Existing Student/Company accounts sign in immediately; new Google users choose `Student` or `Company` (with Company Name & Contact Person) in a Material 3 role-completion Bottom Sheet, and Google-only accounts can set an initial password in `ChangePasswordBottomSheet` without requiring a current password.
  - **Forgot & Reset Password (`ForgotPasswordActivity`, `ResetPasswordActivity`)**: Sends Laravel password reset emails (`POST /api/auth/forgot-password`) and handles in-app resets (`POST /api/auth/reset-password`) via Android Deep Links (`/reset-password/{token}?email=...`) or smart full-URL paste extraction.

### 🧭 Material 3 Navigation & UX
- **Upgraded Bottom Navigation Bar (Student & Company)**: Material 3 soft emerald active pill (`#ECFDF5`), consistent outlined (inactive) + filled (active) vector icon selectors, crisp `1dp` top hairline border, subtle haptic feedback, **tap-active-tab smooth scroll-to-top + refresh**, and **live API badges** (red unread `Messages` count from `GET /api/auth/me` + amber pending `Applicants` count for Companies).

### 🎓 Student / Candidate Portal
- **Dashboard & Analytics**:
  - **Upcoming Interview Invitations**: Calendar Date Badges (`MMM / DD`), `In-Person` / `Online` mode pills, status pills (`Confirmed`, `Requested`, `Pending`), smart filtering hiding past/completed/cancelled/terminal-application interviews, sorted soonest first and capped at the **2** nearest interviews (`See all ›` link when more exist), and inline API-backed `Confirm`, `Reschedule`, `Join Call`, and `View Details` actions.
  - **Interactive 2×2 Stats Grid**: Live API metrics (`Total Apps`, `Pending`, `Shortlisted`, `Accepted`) with one-tap deep navigation into pre-filtered application tabs.
  - **Recent Applications**: Mini 5-step progress bars with explicit stage labels (`Stage 1/5`–`5/5`, distinct neutral `Withdrawn` vs red `Rejected` styling) and personalized opportunity recommendations.
- **Explore Opportunities**: Search and filter job & internship positions via a sticky-footer **Filter & Sort Bottom Sheet** (`Newest`, `Closing Soonest`, `Highest Pay`, `Lowest Pay`, deadline, stipend/salary range, experience level, date posted, and `Verified Companies Only`).
- **One-Tap Application**: Material 3 **Apply Bottom Sheet** supporting `PDF`, `DOC`, and `DOCX` resumes (up to 5MB, profile-synced or custom-attached) and real-time API submission.
- **Application, Offer & Interview Tracking**: Track real-time hiring progress (`Pending`, `Under Review`, `Shortlisted`, `Interviewed`, `Offer Sent`, `Accepted`, `Offer Declined`, `Rejected`, `Withdrawn`), **Accept or Decline Job Offers** (`Offer Acceptance Workflow`), and confirm attendance or request rescheduling (including application-level fallback when `interviewId == 0`) via Material 3 Date & Time Pickers (`MaterialDatePicker` + `MaterialTimePicker`).
- **Resume & Profile Management**: Live API academic credentials (`GPA`, `Major`, `Department`, `Cohort Year`, copyable `Student ID`), deduplicated skill chips, `PDF`/`DOC`/`DOCX` resume viewing/uploading, **Change Password** Bottom Sheet, and **Sign Out** confirmation sheet.

### 🏢 Company / Recruiter Portal
- **Company Dashboard**: Live API overview of active jobs, candidate pipeline KPIs, verification status alerts, upcoming interviews preview (vector calendar icons, clean `Confirmed` pills), and recent submissions showing real API `major` / `cohort_year`.
- **Job Postings & Post/Edit Opportunity**:
  - Create, edit, duplicate, close/reopen, submit, and delete postings (`Active`, `Expired`, `Filled`, `Pending`, `Closed`, `Draft`, `Rejected`) via Material 3 **Filter & Sort** and **Post Actions** Bottom Sheets.
  - Full **Post / Edit Opportunity** form with Material 3 **Option Picker**, **Bullet Input** Bottom Sheets, **Material 3 Date Picker**, and strict server-enforced slot allocation (`accepted_count < slots`).
- **Applicants Management, Offer Workflow & Privacy-First Profile**:
  - Search & **Material 3 Filter & Sort Bottom Sheet**, emoji-free applicant cards with real API `Cohort` & color-coded `GPA` badges, long-press **Bulk Selection Mode**, and **Update Status & Offer Bottom Sheet** (`ReviewApplicantBottomSheet` supporting structured Job Offers and instant **Schedule Interview** auto-advancing early stages to `interviewed`).
  - Privacy-first **Applicant Profile** (`Email` & `Phone` contact details without exposing `Student ID`), deduplicated skills, and **1-Tap Authenticated Resume Download & Open** (`PDF`, `DOC`, `DOCX`).
- **Interviews Hub (`CompanyInterviewsActivity`)**:
  - DB-synced KPIs directly from `data.stats` (`Total`, `Today`, `Upcoming`, `Reschedule`), formatted local dates, clickable emerald `Online Video` meeting links, confirmation-protected `Cancel`, and **Material 3 Schedule / Reschedule Bottom Sheet** (`ScheduleInterviewBottomSheet`).
- **Hiring Reports & A4 PDF Export (`CompanyReportsActivity`)**:
  - Live filtered KPIs from `data.stats` (`Applications`, `Shortlisted`, `Total Hired`, `Hire Rate`), dedicated Search Pill card, Material 3 White + Emerald **`Filter by Role`** & **`Filter by Status`** (including `Offer Sent` and `Offer Declined`) Bottom Sheets with live counts and status dots, and **1-Tap `Export PDF`** generating a multi-page A4 PDF report saved directly to `Downloads` via `MediaStore` with instant `Open` action.
- **Direct Messaging & Notifications**:
  - Shared inbox (`ConversationsActivity`) with instant unread badge sync, `ChatActivity` with pinned interview banner, structured **System Event Cards** (`Interview Confirmed`), status-aware Quick Replies, and role-aware **Notifications Center** with live unread counts (`1`–`9+`).
- **Company Profile & Branding**: Logo & cover uploads, 9-point completeness tracker, clickable metrics, **Edit Company Profile** (including **Account Login Email** editing synced with `SessionManager`), **Account Security**, and **Sign Out** confirmation sheet.

---

## 🛠 Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Java (JDK 11) |
| **UI Framework** | Android XML Layouts, ViewBinding, ViewPager2, Material Design 3 (`com.google.android.material`) |
| **PDF Generation** | Android Native `PdfDocument` + `MediaStore.Downloads` (A4 multi-page export) |
| **Networking** | Retrofit 2, OkHttp 3 (Logging & Sanctum Bearer Token Auth Interceptor) |
| **JSON Parsing** | Google Gson |
| **Authentication & Security** | Laravel Sanctum 4 Bearer Token, AndroidX Credential Manager + Google ID (`googleid`), AndroidX Security Crypto (`EncryptedSharedPreferences`) |
| **Backend API & Database** | Laravel 12 RESTful API (PHP 8.2+) + MySQL RDBMS ([thonpheara/JobsMS](https://github.com/thonpheara/JobsMS)) |

---

## 🚀 Getting Started & Installation

### 1. Prerequisites
- **Android Studio** (Ladybug / Koala or newer recommended)
- **Android SDK** (Min SDK 27 / Target SDK 36)
- Running instance of the **Laravel 12 Backend API** ([thonpheara/JobsMS](https://github.com/thonpheara/JobsMS)) with **MySQL**

### 2. Clone the Repository
```bash
git clone https://github.com/thonpheara/JobsMS-Android.git
cd JobsMS-Android
```

### 3. Configure the Backend API URL
Open `app/src/main/java/com/example/internshipms/network/ApiClient.java` and verify `BASE_URL`:

```java
// Default for Android Emulator connecting to local Laravel server (php artisan serve):
public static final String BASE_URL = "http://10.0.2.2:8000/api/";
```
*(If testing on a physical Android device over Wi-Fi, replace `10.0.2.2` with your computer's local IPv4 address, e.g., `http://192.168.1.100:8000/api/`).*

### 4. Configure Google OAuth (Continue with Google)
1. In **Google Cloud Console** (the same project as your Laravel Web OAuth client), create an **Android** OAuth 2.0 Client ID under **APIs & Services → Credentials**:
   - **Package name:** `com.example.internshipms`
   - **SHA-1 fingerprint:** Extract from your debug keystore:
     ```bash
     keytool -list -v -keystore "%USERPROFILE%\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
     ```
2. Set your **Web Application** OAuth Client ID (`GOOGLE_CLIENT_ID` in Laravel `.env`) inside `app/src/main/res/values/strings.xml`:
   ```xml
   <string name="google_web_client_id">your-google-web-client-id.apps.googleusercontent.com</string>
   ```
3. When testing on a physical device via USB (`http://127.0.0.1:8000/api/`), forward the port first:
   ```bash
   adb reverse tcp:8000 tcp:8000
   ```

### 5. Build & Run
1. Open the project folder in **Android Studio**.
2. Wait for **Gradle Sync** to finish.
3. Start your Laravel backend server:
   ```bash
   php artisan serve
   ```
4. Click **Run ▶** in Android Studio to launch **JobHub** on an emulator or physical device.

---

## 📂 Project Structure

```text
app/src/main/
├── java/com/example/internshipms/
│   ├── network/                         # ApiClient, ApiService (63 API endpoints), AuthInterceptor, AvatarLoader, Json
│   ├── repository/                      # AuthRepository, StudentRepository, CompanyRepository
│   ├── session/                         # SessionManager (encrypted token, role, remember-me & onboarding persistence)
│   ├── view/                            # PullRefreshScrollView, SearchBarHelper, NotificationBadgeHelper, ButtonLoader
│   ├── SplashActivity.java              # Full Emerald Splash + live GET /api/auth/me token validation
│   ├── OnboardingActivity.java          # 3-slide minimalist ViewPager2 onboarding
│   ├── LoginActivity.java               # Sign In + Remember Me + Continue with Google + 429 countdown
│   ├── RegisterActivity.java            # Role-aware Student/Company registration + Continue with Google
│   ├── GoogleCompleteBottomSheet.java   # First-time Google OAuth role & company name completion sheet
│   ├── auth/GoogleAuthHelper.java       # Jetpack Credential Manager + GoogleIdTokenCredential launcher
│   ├── ForgotPasswordActivity.java      # Password reset email request
│   ├── ResetPasswordActivity.java       # Deep-link & in-app password reset
│   ├── Navigator.java                   # Tab switching, haptics, scroll-to-top, live bottom-nav API badges
│   ├── Company*Activity.java            # Company Portal (Dashboard, Jobs, Job Details, Applicants, Interviews, Reports/PDF, Profile)
│   ├── Student*Activity.java            # Student Portal (Dashboard, Explore, Applications, Detail, Resume, Profile)
│   ├── *BottomSheet.java                # Material 3 Bottom Sheets (Apply, Filter, ReviewApplicant, ScheduleInterview, ChangePassword)
│   ├── ConversationsActivity.java       # Shared inbox for Students & Companies
│   ├── ChatActivity.java                # Direct messaging with pinned interviews & system event cards
│   └── NotificationsActivity.java       # Role-aware Notifications Center
└── res/
    ├── layout/                          # Material 3 XML layouts for Activities, Cards, and BottomSheets
    ├── color/                           # State-list selectors (bottom nav, chips, input strokes)
    ├── drawable/                        # Outlined/filled vector icons, selectors, adaptive launcher icon
    ├── drawable-nodpi/                  # Custom editorial onboarding illustrations
    ├── values/                          # Light theme colors, strings (JobHub), and styles
    ├── values-v31/                      # Android 12+ seamless emerald splash theme
    └── values-night/                    # Dark mode theme overrides
```

---

## 👤 Author

- **Thon Pheara** — [@thonpheara](https://github.com/thonpheara)
