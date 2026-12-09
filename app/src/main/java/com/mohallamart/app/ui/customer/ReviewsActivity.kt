package com.mohallamart.app.ui.customer

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.ReviewRow
import com.mohallamart.app.data.ReviewsResponse
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityReviewsBinding
import com.mohallamart.app.databinding.ItemReviewBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch
import java.util.Locale

/** Ek dukaan ke saare customer reviews (rating + comment). */
class ReviewsActivity : BaseActivity() {

    companion object {
        const val EXTRA_STORE_ID = "store_id"
        const val EXTRA_STORE_NAME = "store_name"
    }

    private lateinit var b: ActivityReviewsBinding
    private val adapter = SimpleAdapter<ReviewRow, ItemReviewBinding>(ItemReviewBinding::inflate) { v, r, _ ->
        v.tvStars.text = "★".repeat(r.rating.coerceIn(1, 5)) + "☆".repeat(5 - r.rating.coerceIn(1, 5))
        v.tvWho.text = listOfNotNull(r.userName?.takeIf { it.isNotBlank() }, r.createdAt.prettyTime().takeIf { it.isNotBlank() })
            .joinToString(" • ")
        v.tvComment.text = r.comment ?: ""
        v.tvComment.show(!r.comment.isNullOrBlank())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityReviewsBinding.inflate(layoutInflater)
        setContentView(b.root)
        val storeId = intent.getLongExtra(EXTRA_STORE_ID, 0L)
        if (storeId == 0L) { finish(); return }
        b.tvTitle.text = "←  " + (intent.getStringExtra(EXTRA_STORE_NAME) ?: tr("Reviews", "रिव्यू"))
        b.tvTitle.setOnClickListener { finish() }
        b.rv.layoutManager = LinearLayoutManager(this)
        b.rv.adapter = adapter
        b.progress.show(true)
        lifecycleScope.launch {
            try {
                apiCall { Net.api.storeReviews(storeId) }.onSuccess { render(it) }.onFailure { fail(it) }
            } finally { b.progress.show(false) }
        }
    }

    private fun render(r: ReviewsResponse) {
        if (r.ratingCount == 0) {
            b.tvAvg.text = "⭐ —"
            b.tvDist.text = ""
            b.tvEmpty.emptyState("⭐", tr("No reviews yet. Be the first after your order is delivered!",
                "अभी कोई रिव्यू नहीं। ऑर्डर मिलने के बाद पहला रिव्यू आप दें!"))
            b.tvEmpty.show(true)
            return
        }
        b.tvAvg.text = "⭐ " + String.format(Locale.US, "%.1f", r.ratingAvg ?: 0.0)
        b.tvDist.text = tr("${r.ratingCount} reviews", "${r.ratingCount} रिव्यू") + "\n" +
            (5 downTo 1).joinToString("   ") { "$it★ ${r.distribution.getOrElse(it - 1) { 0 }}" }
        adapter.items = r.reviews
        b.rv.scheduleLayoutAnimation()
    }
}
