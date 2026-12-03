package com.schoolapp.android.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.schoolapp.android.MainActivity
import com.schoolapp.android.R
import com.schoolapp.android.data.DiscussionRepository

object NotificationTopicManager {
    const val CHANNEL_ID_NOTICES = "school_notices"
    private const val PREFS_FCM = "genesis_fcm_prefs"
    private const val PREFS_STUDENT = "genesis_student_prefs"
    private const val KEY_SUBSCRIBED_TOPIC = "subscribed_school_topic"
    private const val KEY_KNOWN_TOPICS = "known_subscribed_topics"

    fun ensureNoticeChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_NOTICES,
                "School Notices & Events",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Official circulars, announcements, and events posted by your school."
                enableVibration(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun topicNameForSchool(schoolId: String): String {
        val clean = schoolId.trim().lowercase().replace("-", "_")
        if (clean.isBlank()) return ""
        return "school_$clean"
    }

    /**
     * Subscribes strictly to the logged-in user's school topic and unsubscribes from any
     * previously subscribed school topics so notifications stay 100% isolated per school.
     */
    fun syncSchoolNoticeTopic(context: Context, schoolId: String) {
        ensureNoticeChannel(context)
        val targetTopic = topicNameForSchool(schoolId)
        if (targetTopic.isBlank()) return

        val prefs = context.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
        val previousTopic = prefs.getString(KEY_SUBSCRIBED_TOPIC, null)
        val knownTopics = prefs.getStringSet(KEY_KNOWN_TOPICS, emptySet()).orEmpty().toMutableSet()
        if (!previousTopic.isNullOrBlank()) {
            knownTopics.add(previousTopic)
        }

        val fcm = FirebaseMessaging.getInstance()
        knownTopics.filter { it.isNotBlank() && it != targetTopic }.forEach { oldTopic ->
            fcm.unsubscribeFromTopic(oldTopic)
                .addOnCompleteListener {
                    Log.i("GenesisFCM", "Unsubscribed from previous school topic: $oldTopic")
                }
        }

        fcm.subscribeToTopic(targetTopic)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    prefs.edit()
                        .putString(KEY_SUBSCRIBED_TOPIC, targetTopic)
                        .putStringSet(KEY_KNOWN_TOPICS, setOf(targetTopic))
                        .apply()
                    Log.i("GenesisFCM", "Subscribed strictly to school notice topic: $targetTopic")
                } else {
                    Log.w("GenesisFCM", "Failed to subscribe to topic $targetTopic", task.exception)
                }
            }
    }

    /**
     * Unsubscribes from all previously subscribed school notice topics (called on Sign Out).
     */
    fun unsubscribeAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
        val topics = prefs.getStringSet(KEY_KNOWN_TOPICS, emptySet()).orEmpty().toMutableSet()
        prefs.getString(KEY_SUBSCRIBED_TOPIC, null)?.takeIf { it.isNotBlank() }?.let { topics.add(it) }

        val fcm = FirebaseMessaging.getInstance()
        topics.forEach { topic ->
            fcm.unsubscribeFromTopic(topic)
                .addOnCompleteListener {
                    Log.i("GenesisFCM", "Unsubscribed on logout from topic: $topic")
                }
        }
        prefs.edit()
            .remove(KEY_SUBSCRIBED_TOPIC)
            .remove(KEY_KNOWN_TOPICS)
            .apply()
    }

    internal fun isIncomingNoticeForActiveSchool(context: Context, incomingSchoolId: String?): Boolean {
        val studentPrefs = context.getSharedPreferences(PREFS_STUDENT, Context.MODE_PRIVATE)
        val loggedIn = studentPrefs.getBoolean("is_logged_in", false)
        if (!loggedIn) return false

        val activeSchoolId = studentPrefs.getString("school_id", "")?.trim().orEmpty()
        val incoming = incomingSchoolId?.trim().orEmpty()
        if (incoming.isBlank() || activeSchoolId.isBlank()) return true
        return incoming.equals(activeSchoolId, ignoreCase = true)
    }
}

class GenesisFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i("GenesisFCM", "New FCM registration token generated: ${token.take(18)}...")
        val studentPrefs = getSharedPreferences("genesis_student_prefs", Context.MODE_PRIVATE)
        val loggedIn = studentPrefs.getBoolean("is_logged_in", false)
        val activeSchoolId = studentPrefs.getString("school_id", "")?.trim().orEmpty()
        if (loggedIn && activeSchoolId.isNotBlank()) {
            NotificationTopicManager.syncSchoolNoticeTopic(this, activeSchoolId)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val incomingSchoolId = message.data["school_id"]
        // Strict school isolation: never show or sync notices belonging to another school or while logged out
        if (!NotificationTopicManager.isIncomingNoticeForActiveSchool(this, incomingSchoolId)) {
            val strayTopic = incomingSchoolId?.let { NotificationTopicManager.topicNameForSchool(it) }.orEmpty()
            if (strayTopic.isNotBlank()) {
                FirebaseMessaging.getInstance().unsubscribeFromTopic(strayTopic)
            }
            Log.i("GenesisFCM", "Dropped cross-school / logged-out notice for school_id=$incomingSchoolId")
            return
        }

        // Class/Section audience filter for Student & Parent devices so targeted fee reminders only alert matching families
        val studentPrefs = getSharedPreferences("genesis_student_prefs", Context.MODE_PRIVATE)
        val activeRole = studentPrefs.getString("user_role", "")?.uppercase().orEmpty()
        val targetType = message.data["target_type"]?.uppercase().orEmpty()
        val targetAudience = message.data["target_audience"]?.trim().orEmpty()
        if ((activeRole == "STUDENT" || activeRole == "PARENT") &&
            targetType != "" && targetType != "ALL" &&
            targetAudience.isNotBlank() &&
            !targetAudience.equals("Entire School", ignoreCase = true)
        ) {
            val myClassName = studentPrefs.getString("class_name", "")?.trim().orEmpty()
            val mySection = studentPrefs.getString("section", "")?.trim().orEmpty()
            val myFull = "$myClassName – Section $mySection"
            val matchesClass = myClassName.isNotBlank() && targetAudience.contains(myClassName, ignoreCase = true)
            val matchesSection = mySection.isBlank() ||
                targetType == "CLASS" ||
                targetAudience.equals(myFull, ignoreCase = true) ||
                targetAudience.contains("Section $mySection", ignoreCase = true)
            if (!matchesClass || !matchesSection) {
                Log.i("GenesisFCM", "Dropped notice targeted to '$targetAudience' (this student is '$myFull')")
                return
            }
        }

        // Immediately refresh Latest Notices in the app so the notice appears live
        DiscussionRepository.fetchNoticesFromBackend(forceRefresh = true)

        val title = message.notification?.title
            ?: message.data["title"]
            ?: "New School Notice"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "Tap to open the notice in your school app."

        showNoticeNotification(title, body)
    }

    private fun showNoticeNotification(title: String, body: String) {
        NotificationTopicManager.ensureNoticeChannel(this)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_tab", "notices")
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, NotificationTopicManager.CHANNEL_ID_NOTICES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(this)
                .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), builder.build())
        } catch (se: SecurityException) {
            Log.w("GenesisFCM", "Notification permission not granted yet: ${se.message}")
        }
    }
}
