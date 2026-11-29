package com.example.floatingplayer;

import android.content.Context;
import android.graphics.PixelFormat;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Toast;
//import andoir.widget.LinerLayout; //same as below private.
import android.net.Uri;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;

import android.widget.LinearLayout;
public class FloatingWindow {

    public interface OnCloseListener {
        void onClose(FloatingWindow window);
    }

    private static final int EDGE_THRESHOLD_DP = 20;
    private static final int PROGRESS_INTERVAL_MS = 500;

    private final Context context;
    private final WindowManager windowManager;
    private final View rootView;
    private final TextureView textureView;
	private final android.widget.LinearLayout controlBar;
    private final SeekBar seekBar;
    private final Button btnPlayPause;
    private final Button btnClose;
    private final WindowManager.LayoutParams params;
    private final MediaPlayer mediaPlayer;
    private final OnCloseListener closeListener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float density;
    private final int edgeThresholdPx;

    private boolean isPlaying = false;
    private boolean isPrepared = false;
    private boolean seekBarDragging = false;
    private boolean isClosed = false;

	private float currentRotation = 0f;
	private Button btnRotate;

	private LinearLayout volumeBar;
	private SeekBar volumeSeekBar;
	private float windowVolume = 1.0f; 


    // 触摸状态
    private int initialX, initialY;
    private float initialTouchX, initialTouchY;
    private int initialWidth, initialHeight;
    private boolean isResizing = false;
    private long touchDownTime;


    public FloatingWindow(Context context, Uri videoUri, int x, int y,
                          int width, int height, OnCloseListener listener) {
        this.context = context;
        this.closeListener = listener;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.density = context.getResources().getDisplayMetrics().density;
        this.edgeThresholdPx = (int) (EDGE_THRESHOLD_DP * density);

        rootView = LayoutInflater.from(context).inflate(R.layout.floating_window, null);
        textureView = rootView.findViewById(R.id.surface_view);
        controlBar = rootView.findViewById(R.id.control_bar);
        seekBar = rootView.findViewById(R.id.seek_bar);
        btnPlayPause = rootView.findViewById(R.id.btn_play_pause);
        btnClose = rootView.findViewById(R.id.btn_close);

		volumeBar = rootView.findViewById(R.id.volume_bar);
		volumeSeekBar = rootView.findViewById(R.id.volume_seek_bar);

        params = new WindowManager.LayoutParams(
                width, height,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = x;
        params.y = y;

        mediaPlayer = new MediaPlayer();

        setupPlayer(videoUri);
        setupTouch();
        setupControls();
    }

    private void setupPlayer(Uri videoUri) {
    	try {
	        String scheme = videoUri.getScheme();
	        if ("content".equals(scheme)) {
            	mediaPlayer.setDataSource(context, videoUri);
        	} else if ("file".equals(scheme)) {
            	mediaPlayer.setDataSource(videoUri.getPath());
        	} else {
        	    mediaPlayer.setDataSource(videoUri.toString());
    	    }

	        mediaPlayer.setOnPreparedListener(mp -> {
	            isPrepared = true;
	            mp.setLooping(true);
				mp.setVolume(windowVolume, windowVolume);
    	        mp.start();
	            isPlaying = true;
	            btnPlayPause.setText("⏸");
            	updateProgressLoop();
        	});

        	mediaPlayer.setOnErrorListener((mp, what, extra) -> {
              
            	Toast.makeText(context, "播放器错误: " + what, Toast.LENGTH_SHORT).show();
            	close();
            	return true;
        	});

        	mediaPlayer.prepareAsync();

    	} catch (Exception e) {
        	Toast.makeText(context, "无法加载视频: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        	close();
    	}
	textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
    		@Override
    		public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
        		mediaPlayer.setSurface(new Surface(st));
	    	}

    		@Override
    		public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {}

    		@Override
    		public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        		try {
                    mediaPlayer.setSurface(null);
                } catch (Exception ignored) {}
                return true;
   		    }
		@Override
		public void onSurfaceTextureUpdated(SurfaceTexture st) {}
	});
    }	

    private void setupTouch() {
        rootView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
				
                    initialX = params.x;
                    initialY = params.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    initialWidth = params.width;
                    initialHeight = params.height;
                    touchDownTime = System.currentTimeMillis();

                    float localX = event.getX();
                    float localY = event.getY();
                    isResizing = localX > params.width - edgeThresholdPx
                            || localY > params.height - edgeThresholdPx
                            || localX < edgeThresholdPx
                            || localY < edgeThresholdPx;


					if (volumeBar.getVisibility() == View.VISIBLE) {
    					int[] loc = new int[2];
    					volumeBar.getLocationOnScreen(loc);
					    float rawX = event.getRawX();
					    float rawY = event.getRawY();
					    if (rawX >= loc[0] && rawX <= loc[0] + volumeBar.getWidth()
					            && rawY >= loc[1] && rawY <= loc[1] + volumeBar.getHeight()) {
					        return false;
					    }	
					}


                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - initialTouchX;
                    float dy = event.getRawY() - initialTouchY;

                    if (isResizing) {
                        // drag to adjust window
                        int newWidth = Math.max(200, initialWidth + (int) dx);
                        int newHeight = Math.max(150, initialHeight + (int) dy);
                        params.width = newWidth;
                        params.height = newHeight;
                    } else {
                        params.x = initialX + (int) dx;
                        params.y = initialY + (int) dy;
                    }
                    windowManager.updateViewLayout(rootView, params);
                    return true;

                case MotionEvent.ACTION_UP:
                    long duration = System.currentTimeMillis() - touchDownTime;
                    float totalDx = Math.abs(event.getRawX() - initialTouchX);
                    float totalDy = Math.abs(event.getRawY() - initialTouchY);

                    if (duration < 200 && totalDx < 10 && totalDy < 10 && !isResizing) {
                        // 点击：切换控制条和播放状态
                        togglePlayPause();
                    }
                    isResizing = false;
                    return true;
            }
            return false;
        });
    }

    private void setupControls() {
        btnPlayPause.setOnClickListener(v -> togglePlayPause());

        btnClose.setOnClickListener(v -> close());

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && isPrepared) {
                    int duration = mediaPlayer.getDuration();
                    mediaPlayer.seekTo((int) ((long) progress * duration / 1000));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                seekBarDragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                seekBarDragging = false;
            }
        });
		btnRotate = rootView.findViewById(R.id.btn_rotate);
		btnRotate.setOnClickListener(v -> {
    			currentRotation = (currentRotation + 90) % 360;
	    		textureView.setRotation(currentRotation);
		});

		volumeSeekBar.setMax(100);
		volumeSeekBar.setProgress((int) (windowVolume * 100));

		volumeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
    		@Override
    		public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
        		if (fromUser) {
            		windowVolume = progress / 100f;
		            mediaPlayer.setVolume(windowVolume, windowVolume);
       			}
    		}
    		@Override public void onStartTrackingTouch(SeekBar sb) {}
    		@Override public void onStopTrackingTouch(SeekBar sb) {}
		});
    }

    private void togglePlayPause() {
        if (!isPrepared) return;

        if (isPlaying) {
            try{
                mediaPlayer.pause();
            } catch (illegalStateException e){}
            
            btnPlayPause.setText("\u25B6"); //code instead exactly emoji.
            controlBar.setVisibility(View.VISIBLE);
			volumeBar.setVisibility(View.VISIBLE);
			
        } else {
            mediaPlayer.start();
            //btnPlayPause.setText("⏸");
			controlBar.setVisibility(View.GONE); //不可见
			volumeBar.setVisibility(View.GONE);
        }
        isPlaying = !isPlaying;
    }

    private void updateProgressLoop() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isPrepared && !seekBarDragging) {
                    int pos = mediaPlayer.getCurrentPosition();
                    int dur = mediaPlayer.getDuration();
                    if (dur > 0) {
                        seekBar.setProgress((int) ((long) pos * 1000 / dur));
                    }
                }
                handler.postDelayed(this, PROGRESS_INTERVAL_MS);
            }
        }, PROGRESS_INTERVAL_MS);
    }

    public void addToWindow() {
        windowManager.addView(rootView, params);
    }

    public void close() {
        if (isClosed) return;
        isClosed = true;
        handler.removeCallbacksAndMessages(null);
        try {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.stop();
            }
        } catch (Exception ignored) {}
        try {
            windowManager.removeView(rootView);
        } catch (Exception ignored) {}
        try {
            mediaPlayer.release();
        } catch (Exception ignored) {}
        if (closeListener != null) {
            closeListener.onClose(this);
        }
    }
}
