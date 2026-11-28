package com.example.floatingplayer;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import android.app.Activity;
import android.os.Environment;
import android.provider.Settings;

import java.io.File;


public class MainActivity extends Activity {

    private static final int OVERLAY_PERMISSION_REQ = 1001;
	private Uri pendingVideoUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

		Intent intent = getIntent();
		if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
        	handleViewIntent(intent.getData());
        	return; // 不展示手动输入界面
    	}
		
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 48, 48, 48);

        EditText pathInput = new EditText(this);
        pathInput.setHint("视频文件绝对路径，如 /sdcard/Movies/test.mp4");
        layout.addView(pathInput);

        Button openBtn = new Button(this);
        openBtn.setText("打开悬浮窗");
        openBtn.setOnClickListener(v -> {
            String path = pathInput.getText().toString().trim();
            if (path.isEmpty()) {
                Toast.makeText(this, "请输入视频路径", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!Settings.canDrawOverlays(this)) {
                requestOverlayPermission();
                return;
            }
            startFloatingService(Uri.fromFile(new File(path)));
        });
        layout.addView(openBtn);

        setContentView(layout);

        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission();
        }
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    		if (!Environment.isExternalStorageManager()) {
        		Intent allFilesIntent = new 
Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
        		startActivity(allFilesIntent);
        		Toast.makeText(this, "请开启“所有文件访问”权限后重试", Toast.LENGTH_LONG).show();
        		return;
    		}
		}
	}
    private void requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(intent, OVERLAY_PERMISSION_REQ);
        }
    }
	private void handleViewIntent(Uri videoUri) {
    	if (!Settings.canDrawOverlays(this)) {
        	// 没有悬浮窗权限，先存起来，等用户授权回来再启动
        	pendingVideoUri = videoUri;
        	requestOverlayPermission();
        	return;
    	}
    	startFloatingService(videoUri);
    	finish();
	}

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == OVERLAY_PERMISSION_REQ) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "需要悬浮窗权限才能播放", Toast.LENGTH_LONG).show();
            }
			if (Settings.canDrawOverlays(this) && pendingVideoUri != null){
				startFloatingService(pendingVideoUri);
				pendingVideoUri = null;
				finish();
			}
        }
    }

    private void startFloatingService(Uri videoUri) {
        Intent serviceIntent = new Intent(this, FloatingService.class);
        serviceIntent.setAction(FloatingService.ACTION_OPEN_VIDEO);
        serviceIntent.putExtra(FloatingService.EXTRA_VIDEO_URI, videoUri);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }
}
