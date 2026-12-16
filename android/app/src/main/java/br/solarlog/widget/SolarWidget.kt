package br.solarlog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

/** Dados do dia lidos do branch `data` (gravado pelo workflow coleta.yml). */
private const val DATA_URL = "https://raw.githubusercontent.com/Leandro-Videira-Ferraz/solarlog/data/days/"
private const val APP_URL = "https://leandro-videira-ferraz.github.io/solarlog/"
private const val TARIFA = 0.90 // R$/kWh, igual ao padrão do app
private val TZ = TimeZone.getTimeZone("America/Sao_Paulo")

private class Day(val p: List<Pair<Int, Double>>, val kwh: Double)

class SolarWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val cal = Calendar.getInstance(TZ)
                val day = runCatching { fetch(cal) }.getOrNull()
                for (id in ids) mgr.updateAppWidget(id, render(ctx, ids, day, cal))
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun fetch(cal: Calendar): Day? {
        val month = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = TZ }.format(cal.time)
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TZ }.format(cal.time)
        val c = URL("$DATA_URL$month.json?t=${System.currentTimeMillis() / 60000}").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        try {
            if (c.responseCode != 200) return null
            val d = JSONObject(c.inputStream.bufferedReader().readText()).optJSONObject(key) ?: return null
            val arr = d.optJSONArray("p")
            val pts = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONArray(it).let { a -> a.getInt(0) to a.getDouble(1) } }
            return Day(pts, d.optDouble("kwh", 0.0))
        } finally {
            c.disconnect()
        }
    }

    private fun render(ctx: Context, ids: IntArray, d: Day?, cal: Calendar): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_solar)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val last = d?.p?.lastOrNull()
        // leitura antiga (> 45 min) = sem geração agora (noite ou coleta parada)
        val live = last != null && nowMin - last.first <= 45
        v.setTextViewText(R.id.power, if (live) "${br(last!!.second, 2)} kW" else "0,00 kW")
        v.setTextViewText(R.id.sub, if (live) "agora" else if (d == null) "sem dados" else "sem geração agora")
        v.setTextViewText(R.id.energy, if (d != null) "${br(d.kwh, 1)} kWh" else "— kWh")
        v.setTextViewText(R.id.saving, if (d != null) "hoje · R$ ${br(d.kwh * TARIFA, 2)}" else "hoje")
        val hhmm = "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        v.setTextViewText(R.id.updated, "atualizado $hhmm")
        d?.let { v.setImageViewBitmap(R.id.curve, curve(it.p)) }

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(Intent.ACTION_VIEW, Uri.parse(APP_URL)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        v.setOnClickPendingIntent(R.id.root, open)
        val refresh = Intent(ctx, SolarWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        v.setOnClickPendingIntent(
            R.id.refresh,
            PendingIntent.getBroadcast(ctx, 1, refresh, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )
        return v
    }

    /** Curva do dia (05h–19h) em área âmbar. */
    private fun curve(p: List<Pair<Int, Double>>): Bitmap {
        val w = 480; val h = 160
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (p.size < 2) return bmp
        val c = Canvas(bmp)
        val x0 = 5 * 60f; val x1 = 19 * 60f
        val top = maxOf(p.maxOf { it.second }, 0.5).toFloat() * 1.1f
        fun x(m: Int) = ((m - x0) / (x1 - x0)).coerceIn(0f, 1f) * w
        fun y(kw: Double) = h - 3f - (kw.toFloat() / top) * (h - 6f)
        val line = Path().apply { moveTo(x(p[0].first), y(p[0].second)); p.drop(1).forEach { lineTo(x(it.first), y(it.second)) } }
        val area = Path(line).apply { lineTo(x(p.last().first), h.toFloat()); lineTo(x(p[0].first), h.toFloat()); close() }
        c.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#f5a623"); alpha = 70 })
        c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#f5a623"); style = Paint.Style.STROKE; strokeWidth = 4f; strokeJoin = Paint.Join.ROUND
        })
        return bmp
    }

    private fun br(n: Double, dec: Int) = String.format(Locale("pt", "BR"), "%.${dec}f", n)
}
