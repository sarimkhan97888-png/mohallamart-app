package com.mohallamart.app.ui.admin

import android.os.Bundle
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.databinding.ActivityAdminPanelBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.tr

/** Admin panel (Profile se khulta hai): Dashboard, Requests, Shops, Users, Orders, Support. */
class AdminPanelActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityAdminPanelBinding.inflate(layoutInflater)
        setContentView(b.root)
        if (!Net.prefs.loggedIn || !Net.prefs.isAdmin) { finish(); return }
        b.tvHeader.text = tr("Admin panel", "एडमिन पैनल")
        b.btnBack.setOnClickListener { finish() }
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.container, AdminFragment().apply { arguments = Bundle().apply { putBoolean("embedded", true) } })
                .commit()
        }
    }
}
