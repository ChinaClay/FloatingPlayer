package com.example.floatingplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import java.util.ArrayList;
import java.util.List;

import android.net.Uri;



public class FloatingService extends Service implements FloatingWindow.OnCloseListener {

    public static final String ACTION_OPEN_VIDEO = "open_video";
    public static final String EXTRA_VIDEO_URI = "video_uri";
	
    private final List<FloatingWindow> windows = new ArrayList<>();
    private int offsetCounter = 0;
    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1, buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
		if (intent != null && ACTION_OPEN_VIDEO.equals(intent.getAction())) {
			Uri uri;
        	if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            	uri = intent.getParcelableExtra(EXTRA_VIDEO_URI, Uri.class);
        	} else {
            	uri = intent.getParcelableExtra(EXTRA_VIDEO_URI);
	        }
    	    if (uri != null) {
        	    openWindow(uri);
        	}
    	}
		return START_NOT_STICKY;
	}            

    private void openWindow(Uri videoUri) {
        int baseX = 100 + (offsetCounter % 5) * 40;
        int baseY = 200 + (offsetCounter % 5) * 40;
        offsetCounter++;

        FloatingWindow window = new FloatingWindow(
                this, videoUri, baseX, baseY, 480, 320, this
        );
        window.addToWindow();
        windows.add(window);
    }

    @Override
    public void onClose(FloatingWindow window) {
        boolean wasTracked = windows.remove(window);
        if (wasTracked && windows.isEmpty()) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        // Iterate a snapshot; close() is now idempotent so the onClose callback
        // won't loop back and trigger stopSelf() again.
        for (FloatingWindow w : new ArrayList<>(windows)) {
            w.close();
        }
        windows.clear();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "floating_channel", "悬浮播放器",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, "floating_channel");
        } else {
            builder = new Notification.Builder(this);
        }
        return builder
                .setContentTitle("悬浮播放器运行中")
                .setContentText("多个视频窗口正在播放")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();
    }
}
