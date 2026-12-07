package com.amanecer.despertador;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        Diag.log(context, "Receptor activado: " + action);
        if (AlarmScheduler.ACTION_FIRE.equals(action)) {
            Intent svc = new Intent(context, AlarmService.class)
                    .setAction(AlarmService.ACTION_START)
                    .putExtras(intent);
            try {
                context.startForegroundService(svc);
            } catch (Exception e) {
                Diag.log(context, "ERROR al iniciar el servicio: " + e);
            }
            int id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1);
            long alarmAt = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_AT, System.currentTimeMillis());
            if (id > 0) AlarmScheduler.afterFired(context, id, alarmAt);
        } else {
            // Arranque, actualización de la app o cambio de hora: reprogramar todo
            AlarmScheduler.rescheduleAll(context);
        }
    }
}
