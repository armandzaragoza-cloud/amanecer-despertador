package com.amanecer.despertador;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Una alarma y su almacenamiento en SharedPreferences. */
public class Alarm {
    public int id;
    public int hour = 7;
    public int minute = 0;
    /** Bit 0 = lunes ... bit 6 = domingo. 0 = una sola vez. */
    public int days = 0x1F;
    public String sound = NatureSound.BIRDS;
    /** Minutos de amanecer previos a la hora de la alarma (0 = sin amanecer). */
    public int sunriseMin = 20;
    public int volume = 40;
    public boolean vibrate = false;
    public boolean enabled = true;
    public String label = "";

    static final String[] DAY_SHORT = {"L", "M", "X", "J", "V", "S", "D"};

    public String timeText() {
        return String.format(Locale.getDefault(), "%02d:%02d", hour, minute);
    }

    public String daysText() {
        if (days == 0) return "Una vez";
        if (days == 0x7F) return "Todos los días";
        if (days == 0x1F) return "Lunes a viernes";
        if (days == 0x60) return "Fin de semana";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((days & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(DAY_SHORT[i]);
            }
        }
        return sb.toString();
    }

    /** Próxima hora (ms) en la que debe sonar la alarma, estrictamente posterior a 'after'. */
    public long nextAlarmTime(long after) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(after);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 9; i++) {
            if (c.getTimeInMillis() > after) {
                if (days == 0) return c.getTimeInMillis();
                int idx = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // lunes = 0
                if ((days & (1 << idx)) != 0) return c.getTimeInMillis();
            }
            c.add(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.HOUR_OF_DAY, hour);
            c.set(Calendar.MINUTE, minute);
        }
        return c.getTimeInMillis();
    }

    JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("h", hour);
        o.put("m", minute);
        o.put("d", days);
        o.put("s", sound);
        o.put("sr", sunriseMin);
        o.put("v", volume);
        o.put("e", enabled);
        o.put("l", label);
        o.put("vb", vibrate);
        return o;
    }

    static Alarm fromJson(JSONObject o) {
        Alarm a = new Alarm();
        a.id = o.optInt("id");
        a.hour = o.optInt("h", 7);
        a.minute = o.optInt("m", 0);
        a.days = o.optInt("d", 0);
        a.sound = o.optString("s", NatureSound.BIRDS);
        a.sunriseMin = o.optInt("sr", 20);
        a.volume = o.optInt("v", 40);
        a.vibrate = o.optBoolean("vb", false);
        a.enabled = o.optBoolean("e", true);
        a.label = o.optString("l", "");
        return a;
    }

    // ---------- almacenamiento ----------

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
    }

    public static List<Alarm> loadAll(Context c) {
        List<Alarm> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        list.sort((x, y) -> (x.hour * 60 + x.minute) - (y.hour * 60 + y.minute));
        return list;
    }

    public static void saveAll(Context c, List<Alarm> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Alarm a : list) arr.put(a.toJson());
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("list", arr.toString()).apply();
    }

    public static Alarm get(Context c, int id) {
        for (Alarm a : loadAll(c)) if (a.id == id) return a;
        return null;
    }

    public static void put(Context c, Alarm alarm) {
        List<Alarm> list = loadAll(c);
        if (alarm.id <= 0) {
            int next = prefs(c).getInt("nextId", 1);
            alarm.id = next;
            prefs(c).edit().putInt("nextId", next + 1).apply();
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == alarm.id) {
                list.set(i, alarm);
                saveAll(c, list);
                return;
            }
        }
        list.add(alarm);
        saveAll(c, list);
    }

    public static void delete(Context c, int id) {
        List<Alarm> list = loadAll(c);
        list.removeIf(a -> a.id == id);
        saveAll(c, list);
    }
}
