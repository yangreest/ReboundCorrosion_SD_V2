package com.example.gtj_f230_rebound_corrosion.base.activity;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.viewbinding.ViewBinding;

import com.blankj.utilcode.util.SPUtils;
import com.blankj.utilcode.util.ToastUtils;
import com.example.gtj_f230_rebound_corrosion.StaticConstant;
import com.example.gtj_f230_rebound_corrosion.base.utils.CustomDensityUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.OtherUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.WifiUtils;
import com.example.gtj_f230_rebound_corrosion.base.view.ProgressiveDialog;
import com.example.gtj_f230_rebound_corrosion.base.view.TitleBar;
import com.inuker.bluetooth.library.BluetoothManager;
import com.inuker.bluetooth.library.Constants;
import com.inuker.bluetooth.library.connect.listener.BleConnectStatusListener;
import com.inuker.bluetooth.library.connect.response.BleNotifyResponse;
import com.orhanobut.logger.Logger;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public abstract class BaseActivity<T extends ViewBinding> extends AppCompatActivity {
    private static final int BLE_NOTIFY_RETRY_DELAY = 500;    //订阅失败后的重试延迟(ms)

    //电池电量Receiver
    private BroadcastReceiver mBatteryReceiver;
    //缝宽|回弹|锈蚀 连接状态
    private Disposable deviceStatusDisposable;

    //蓝牙连接管理
    private BleConnectStatusListener bleConnectStatusListener;
    private String currentBleMac;
    //当前设备对应的蓝牙特征值（锈蚀仪与回弹仪不同）
    private UUID bleServiceUuid;
    private UUID bleNotifyUuid;
    private UUID bleWriteUuid;

    protected ProgressiveDialog progressiveDialog;
    protected ExecutorService executorService;
    protected Handler uiHandler;
    private boolean isHideKeyboard;
    protected boolean isExist;
    protected boolean isShow;

    protected T binding;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //保持屏幕常亮
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        //隐藏状态栏和导航栏（全屏沉浸式）- 使用 WindowCompat 在 setContentView 前设置
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // API 30+ 使用 WindowCompat 设置
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            // 旧版本使用过时的 API（兼容性）
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
            @SuppressWarnings("deprecation") WindowManager.LayoutParams params = getWindow().getAttributes();
            params.systemUiVisibility = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE;
            getWindow().setAttributes(params);
        }
        //屏幕适配
        CustomDensityUtils.setCustomDensity(this, getApplication());
        //
        progressiveDialog = new ProgressiveDialog(this);
        progressiveDialog.setTvContent("加载中...");
        executorService = Executors.newFixedThreadPool(1);
        uiHandler = new Handler(Looper.getMainLooper());
        isExist = true;
        //
        binding = getBinding();
        setContentView(binding.getRoot());
        // API 30+ 在 setContentView 后隐藏系统栏
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        setHideKeyboard();
        initLabel();
        initView();
        initBluetooth();
    }

    /**
     * 蓝牙模板方法：返回当前页面需要订阅的设备MAC，返回空则不启用蓝牙连接管理
     */
    protected String getBluetoothMac() {
        return null;
    }

    /**
     * 蓝牙模板方法：当前页面设备是否为回弹仪（决定使用哪组蓝牙特征值）
     */
    protected boolean isReboundDevice() {
        return false;
    }

    /**
     * 蓝牙模板方法：收到设备通知数据（仅在页面可见时回调）
     */
    protected void onBluetoothDataReceived(byte[] data) {
    }

    /**
     * 蓝牙模板方法：连接状态变化
     */
    protected void onBluetoothConnectionChanged(boolean connected) {
    }

    /**
     * 向当前订阅设备写入蓝牙命令
     */
    protected void sendBluetoothCommand(byte[] data) {
        if (!TextUtils.isEmpty(currentBleMac)) {
            BluetoothManager.writeBluetooth(currentBleMac, bleServiceUuid, bleWriteUuid, data);
        }
    }

    private void initBluetooth() {
        currentBleMac = getBluetoothMac();
        if (TextUtils.isEmpty(currentBleMac)) return;

        resolveBleUuids();

        bleConnectStatusListener = new BleConnectStatusListener() {
            @Override
            public void onConnectStatusChanged(String mac, int status) {
                if (status == Constants.STATUS_CONNECTED) {
                    onBluetoothConnectionChanged(true);
                    startBleNotify();
                } else if (status == Constants.STATUS_DISCONNECTED) {
                    onBluetoothConnectionChanged(false);
                    BluetoothManager.unNotifyBluetoothDevice(currentBleMac, bleServiceUuid, bleNotifyUuid);
                }
            }
        };

        BluetoothManager.registerConnectStatusListener(currentBleMac, bleConnectStatusListener);

        if (BluetoothManager.getConnectStatus(currentBleMac)) {
            startBleNotify();
            onBluetoothConnectionChanged(true);
        }
    }

    private void resolveBleUuids() {
        if (isReboundDevice()) {
            bleServiceUuid = StaticConstant.USR_SERVICE1_UUID;
            bleNotifyUuid = StaticConstant.USR_CHARACTER_NOTIFY1_UUID;
            bleWriteUuid = StaticConstant.USR_CHARACTER_WRITE1_UUID;
        } else {
            bleServiceUuid = StaticConstant.USR_SERVICE_UUID;
            bleNotifyUuid = StaticConstant.USR_CHARACTER_NOTIFY_UUID;
            bleWriteUuid = StaticConstant.USR_CHARACTER_WRITE_UUID;
        }
    }

    private void startBleNotify() {
        startBleNotify(true);
    }

    private void startBleNotify(boolean allowRetry) {
        BluetoothManager.notifyBluetoothDevice(currentBleMac, bleServiceUuid, bleNotifyUuid, new BleNotifyResponse() {
            @Override
            public void onNotify(UUID service, UUID character, byte[] value) {
                if (isShow) {
                    onBluetoothDataReceived(value);
                }
            }

            @Override
            public void onResponse(int code) {
                if (code != Constants.REQUEST_SUCCESS) {
                    Logger.e("startBleNotify failed: code=" + code + ", mac=" + currentBleMac
                            + ", service=" + bleServiceUuid + ", notify=" + bleNotifyUuid);
                    if (allowRetry) {
                        new Handler(Looper.getMainLooper()).postDelayed(() -> startBleNotify(false), BLE_NOTIFY_RETRY_DELAY);
                    }
                }
            }
        });
    }

    protected abstract T getBinding();

    protected abstract void initLabel();

    protected abstract void initView();

    @Override
    protected void onStart() {
        super.onStart();
        this.isShow = true;
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        this.isShow = true;
    }

    @Override
    protected void onStop() {
        super.onStop();
        this.isShow = false;
    }

    /**
     * 电池电量
     */
    protected void initBatteryReceiver(TitleBar navigationBar) {
        mBatteryReceiver = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                    int status = intent.getIntExtra("status", BatteryManager.BATTERY_STATUS_UNKNOWN);
                    if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
                        navigationBar.setivBattery(true);
                    } else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) {
                        navigationBar.setivBattery(false);
                    }
                }
                //
                int level = intent.getIntExtra("level", 0);  //电池剩余电量
                int scale = intent.getIntExtra("scale", 0);  //获取电池满电量数值
                navigationBar.setBatteryLevel(level, scale);
            }
        };
        registerReceiver(mBatteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    /**
     * 缝宽|回弹|锈蚀
     */
    public void initDeviceStatusExecutor(TitleBar navigationBar) {
        deviceStatusDisposable = Observable.interval(2, TimeUnit.SECONDS).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(aLong -> {
            if (isShow) {
                String wifiName = SPUtils.getInstance().getString(StaticConstant.SP_F230_WIFI_NAME);
                if (!TextUtils.isEmpty(wifiName)) {
                    String wifiSsid = WifiUtils.getInstance(this).getConnectWifiSsid();
                    navigationBar.setIvF230WIFI(TextUtils.equals(wifiName, wifiSsid));
                } else {
                    navigationBar.setIvF230WIFI(false);
                }
                //回弹
                String spMac_REBOUND = SPUtils.getInstance().getString(StaticConstant.SP_REBOUND_BLE_MAC);
                if (!TextUtils.isEmpty(spMac_REBOUND)) {
                    boolean connectStatus = BluetoothManager.getConnectStatus(spMac_REBOUND);
                    if (!connectStatus && !BluetoothManager.isScanning()) {
                        BluetoothManager.connectBluetoothDevice(spMac_REBOUND, null);
                    }
                    navigationBar.setIvReboundBluetooth(connectStatus);
                } else {
                    navigationBar.setIvReboundBluetooth(false);
                }
                //锈蚀
                String spMac_CORROSION = SPUtils.getInstance().getString(StaticConstant.SP_CORROSION_BLE_MAC);
                if (!TextUtils.isEmpty(spMac_CORROSION)) {
                    boolean connectStatus = BluetoothManager.getConnectStatus(spMac_CORROSION);
                    if (!connectStatus && !BluetoothManager.isScanning()) {
                        BluetoothManager.connectBluetoothDevice(spMac_CORROSION, null);
                    }
                    navigationBar.setIvCorBluetooth(connectStatus);
                } else {
                    navigationBar.setIvCorBluetooth(false);
                }
            }
        });
    }

    /**
     * 隐藏软键盘
     */
    protected void setHideKeyboard() {
        this.isHideKeyboard = true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (isHideKeyboard && ev.getAction() == MotionEvent.ACTION_DOWN) {
            View v = getCurrentFocus();
            if (OtherUtils.isShouldHideInput(v, ev)) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                }
            }
            return super.dispatchTouchEvent(ev);
        }
        // 必不可少，否则所有的组件都不会有TouchEvent了
        if (getWindow().superDispatchTouchEvent(ev)) {
            return true;
        }
        return onTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (uiHandler != null) {
            uiHandler.removeCallbacksAndMessages(null);
        }
        if (mBatteryReceiver != null) {
            unregisterReceiver(mBatteryReceiver);
        }
        if (deviceStatusDisposable != null) {
            deviceStatusDisposable.dispose();
            deviceStatusDisposable = null;
        }
        //蓝牙清理
        if (!TextUtils.isEmpty(currentBleMac)) {
            BluetoothManager.unNotifyBluetoothDevice(currentBleMac, bleServiceUuid, bleNotifyUuid);
            if (bleConnectStatusListener != null) {
                BluetoothManager.unregisterConnectStatusListener(currentBleMac, bleConnectStatusListener);
            }
        }
        if (!executorService.isShutdown()) {
            executorService.shutdownNow();
        }
        ToastUtils.cancel();
    }
}
