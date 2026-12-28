package app.kliq.lite.android.social

import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import app.kliq.lite.BuildConfig
import app.kliq.lite.R
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import io.getstream.android.push.firebase.FirebasePushDeviceGenerator
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.notifications.handler.NotificationConfig
import io.getstream.chat.android.client.token.TokenProvider
import io.getstream.chat.android.models.User
import io.getstream.chat.android.ui.feature.channels.ChannelListActivity
import org.json.JSONObject
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

// The server derives the Stream user from the verified Firebase ID token.
private class SocialTokens(private val account: FirebaseUser) : TokenProvider {
    override fun loadToken(): String = runCatching {
        val jwt = requireNotNull(Tasks.await(account.getIdToken(false), 15, TimeUnit.SECONDS).token)
        val conn = URL(BuildConfig.SOCIAL_URL).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $jwt")
            check(conn.responseCode == 200)
            val response = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            check(response.getString("userId") == account.uid)
            response.getString("token")
        } finally { conn.disconnect() }
    }.getOrDefault("")
}

class SocialActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private lateinit var enter: Button
    private lateinit var status: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 60, 36, 36)
        }
        setContentView(ScrollView(this).apply { addView(form) })
        form.addView(TextView(this).apply { setText(R.string.social_notice) })
        val email = EditText(this).apply {
            setHint(R.string.social_email)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val password = EditText(this).apply {
            setHint(R.string.social_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSaveEnabled = false
        }
        form.addView(email)
        form.addView(password)
        enter = Button(this).apply { setText(R.string.social_enter) }
        form.addView(enter)
        status = TextView(this)
        form.addView(status)
        val current = auth.currentUser
        if (current != null) {
            email.setText(current.email)
            email.isEnabled = false
            password.visibility = android.view.View.GONE
            form.addView(Button(this).apply {
                setText(R.string.social_exit)
                setOnClickListener {
                    isEnabled = false
                    enter.isEnabled = false
                    if (ChatClient.isInitialized) ChatClient.instance().disconnect(true).enqueue {
                        runOnUiThread { auth.signOut(); finish() }
                    } else { auth.signOut(); finish() }
                }
            })
        }
        enter.setOnClickListener {
            if (current != null) { connect(current); return@setOnClickListener }
            val address = email.text.toString().trim()
            val secret = password.text.toString()
            password.text.clear()
            if (address.isEmpty() || secret.isEmpty()) { failed(); return@setOnClickListener }
            enter.isEnabled = false
            auth.signInWithEmailAndPassword(address, secret).addOnCompleteListener(this) {
                if (it.isSuccessful) recreate() else failed()
            }
        }
    }

    private fun failed() {
        enter.isEnabled = true
        status.setText(R.string.social_failed)
    }

    private fun connect(account: FirebaseUser) {
        enter.isEnabled = false
        val ctx = applicationContext
        val client = if (ChatClient.isInitialized) ChatClient.instance() else
            ChatClient.Builder("strm_pk_vwcbwtm8z77f", ctx).notifications(NotificationConfig(
                pushDeviceGenerators = listOf(FirebasePushDeviceGenerator(providerName = "kliq", context = ctx))
            )).build()
        fun open() {
            if (isFinishing || isDestroyed || auth.currentUser?.uid != account.uid) return
            enter.isEnabled = true
            startActivity(ChannelListActivity.createIntent(this))
        }
        if (client.getCurrentUser()?.id == account.uid) { open(); return }
        client.connectUser(User(id = account.uid), SocialTokens(account)).enqueue { result ->
            runOnUiThread { if (result is io.getstream.result.Result.Success) open() else failed() }
        }
    }
}
