package hu.trustnote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import hu.trustnote.ui.MainViewModel
import hu.trustnote.ui.TrustNoteApp
import hu.trustnote.ui.theme.TrustNoteTheme

class MainActivity : FragmentActivity() {

    private val vm: MainViewModel by viewModels()
    private val handler = Handler(Looper.getMainLooper())
    private val delayedLock = Runnable { vm.lock() }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) vm.lock()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Képernyőkép, képernyőfelvétel és a "legutóbbi alkalmazások" előnézet tiltása.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ContextCompat.registerReceiver(
            this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            TrustNoteTheme {
                TrustNoteApp(vm)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(delayedLock)
    }

    override fun onResume() {
        super.onResume()
        vm.externalActivityActive = false
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        if (vm.externalActivityActive) {
            // Képválasztó van előtérben: ha 2 percen belül nem térünk vissza, zárolunk.
            handler.postDelayed(delayedLock, 120_000)
        } else {
            // Háttérbe került az app → azonnali zárolás, a kulcs törlődik a memóriából.
            vm.lock()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(delayedLock)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }
}
