package com.ivantrj.glasslauncher;

import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Current weather for the TV's approximate location, no API keys:
 *  - location from the internet address (get.geojs.io), refreshed once a day;
 *  - forecast from Open-Meteo, refreshed at most every 30 minutes and only
 *    when the home screen comes to the front (no background polling).
 * Results are cached in SharedPreferences so the screen shows something instantly.
 */
final class Weather {

    static final long MAX_AGE_MS = 30 * 60 * 1000L;
    private static final long LOCATION_MAX_AGE_MS = 24 * 60 * 60 * 1000L;

    final int temp, high, low, code;
    final boolean isDay;
    final String city;
    final long fetchedAt;

    private Weather(int temp, int high, int low, int code, boolean isDay, String city, long fetchedAt) {
        this.temp = temp;
        this.high = high;
        this.low = low;
        this.code = code;
        this.isDay = isDay;
        this.city = city;
        this.fetchedAt = fetchedAt;
    }

    boolean stale() { return System.currentTimeMillis() - fetchedAt > MAX_AGE_MS; }

    static Weather cached(SharedPreferences p) {
        if (!p.contains("w_at")) return null;
        return new Weather(p.getInt("w_temp", 0), p.getInt("w_high", 0), p.getInt("w_low", 0),
                p.getInt("w_code", 0), p.getBoolean("w_day", true), p.getString("w_city", ""), p.getLong("w_at", 0));
    }

    /** Blocking network call: run off the main thread. Returns null on failure. */
    static Weather fetch(SharedPreferences p) {
        try {
            long now = System.currentTimeMillis();
            if (now - p.getLong("loc_at", 0) > LOCATION_MAX_AGE_MS) {
                JSONObject geo = new JSONObject(get("https://get.geojs.io/v1/ip/geo.json"));
                p.edit()
                        .putFloat("loc_lat", (float) geo.getDouble("latitude"))
                        .putFloat("loc_lon", (float) geo.getDouble("longitude"))
                        .putString("loc_city", geo.optString("city", ""))
                        .putLong("loc_at", now)
                        .apply();
            }
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                            + "&current=temperature_2m,weather_code,is_day"
                            + "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto",
                    p.getFloat("loc_lat", 0), p.getFloat("loc_lon", 0));
            JSONObject json = new JSONObject(get(url));
            JSONObject current = json.getJSONObject("current");
            JSONObject daily = json.getJSONObject("daily");
            Weather w = new Weather(
                    (int) Math.round(current.getDouble("temperature_2m")),
                    (int) Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)),
                    (int) Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)),
                    current.getInt("weather_code"),
                    current.getInt("is_day") == 1,
                    p.getString("loc_city", ""),
                    now);
            p.edit().putInt("w_temp", w.temp).putInt("w_high", w.high).putInt("w_low", w.low)
                    .putInt("w_code", w.code).putBoolean("w_day", w.isDay).putString("w_city", w.city)
                    .putLong("w_at", now).apply();
            return w;
        } catch (Exception e) {
            return null;
        }
    }

    /** WMO weather interpretation codes, as used by Open-Meteo. */
    String condition() {
        if (code == 0) return isDay ? "Sunny" : "Clear";
        if (code == 1) return "Mostly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code == 85 || code == 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "";
    }

    WeatherIcon.Kind icon() {
        if (code <= 1) return isDay ? WeatherIcon.Kind.SUN : WeatherIcon.Kind.MOON;
        if (code == 2) return isDay ? WeatherIcon.Kind.PARTLY_DAY : WeatherIcon.Kind.PARTLY_NIGHT;
        if (code == 3) return WeatherIcon.Kind.CLOUD;
        if (code == 45 || code == 48) return WeatherIcon.Kind.FOG;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return WeatherIcon.Kind.SNOW;
        if (code >= 95) return WeatherIcon.Kind.THUNDER;
        return WeatherIcon.Kind.RAIN;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
