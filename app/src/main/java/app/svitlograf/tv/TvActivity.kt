package app.svitlograf.tv

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import app.svitlograf.Alarms
import app.svitlograf.R
import app.svitlograf.Store
import app.svitlograf.Sync
import com.google.android.material.button.MaterialButton

/** Android TV entry point: the board, with refresh and the address settings. */
class TvActivity : AppCompatActivity() {
    private lateinit var board: TvBoard

    override fun onCreate(savedInstanceState: Bundle?) {
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tv_board)
        board = TvBoard(findViewById(R.id.tv_root), interactive = true)
        findViewById<MaterialButton>(R.id.tv_refresh).setOnClickListener { Sync.now(this) }
        findViewById<MaterialButton>(R.id.tv_settings).setOnClickListener {
            startActivity(Intent(this, TvSettingsActivity::class.java))
        }
        Sync.schedulePeriodic(this)
        if (Store.load(this) == null) Sync.now(this)
    }

    override fun onStart() {
        super.onStart()
        board.start()
        findViewById<MaterialButton>(R.id.tv_refresh).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        Alarms.reschedule(this)
    }

    override fun onStop() {
        board.stop()
        super.onStop()
    }
}
