package com.example.gtj_f230_rebound_corrosion.rebound.activity.testing;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;

import com.blankj.utilcode.util.SPUtils;
import com.blankj.utilcode.util.ToastUtils;
import com.example.gtj_f230_rebound_corrosion.R;
import com.example.gtj_f230_rebound_corrosion.StaticConstant;
import com.example.gtj_f230_rebound_corrosion.base.activity.BaseActivity;
import com.example.gtj_f230_rebound_corrosion.base.model.RebounderZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.model.ZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.storage.GreenDaoHelper;
import com.example.gtj_f230_rebound_corrosion.base.utils.BeepSoundVibrateUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.BytesConversion;
import com.example.gtj_f230_rebound_corrosion.base.utils.OptionsPickerViewUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.OtherUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.StringUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.ViewUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.rectify.RebounderUtils;
import com.example.gtj_f230_rebound_corrosion.base.view.StyleAlertDialog;
import com.example.gtj_f230_rebound_corrosion.databinding.ActRebounderDetectBinding;
import com.example.gtj_f230_rebound_corrosion.functions.database.greenDao.db.ZoneBeanDao;
import com.example.gtj_f230_rebound_corrosion.rebound.adapter.TestingListAdapter2;
import com.example.gtj_f230_rebound_corrosion.rebound.model.RebounderBean;
import com.example.gtj_f230_rebound_corrosion.rebound.model.RebounderConfigBean;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

@SuppressLint({"SetTextI18n", "DefaultLocale"})
public class RebounderDetectActivity extends BaseActivity<ActRebounderDetectBinding> {
    private int pouringSurfaceId, detectionSurfaceId, detectionAngleId, detectionPumpingId = -1, detectionStandardId;
    private RebounderConfigBean rebounderConfigBean;
    private RebounderConfigBean.RConfigBean rConfigBean;
    private int color999, color333, colorLink;

    private final List<RebounderBean> testingList = new ArrayList<>();
    private TestingListAdapter2 testingListAdapter2;
    private BeepSoundVibrateUtils beepSoundVibrateUtils;
    private int testCountForArea;  //每个测区测点数（标准28为10，其余16）
    private ZoneBean zoneBean;

    private final List<Integer> tempList = new ArrayList<>();

    @Override
    protected ActRebounderDetectBinding getBinding() {
        return ActRebounderDetectBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initLabel() {
        zoneBean = (ZoneBean) getIntent().getSerializableExtra("ZoneBean");
        //根据工程+构件编号查询数据库，获取最新数据
        if (zoneBean != null) {
            List<ZoneBean> list = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().queryBuilder().where(ZoneBeanDao.Properties.ProjectName.eq(zoneBean.projectName), ZoneBeanDao.Properties.Number.eq(zoneBean.number)).list();
            if (!list.isEmpty()) {
                zoneBean = list.get(0);
            }
        }
        if (zoneBean == null) {
            return;
        }
        initBatteryReceiver(binding.navigationBar);
        initDeviceStatusExecutor(binding.navigationBar);

        binding.navigationBar.setTitleText("回弹检测").setProjectName(zoneBean.projectName).setZoneName(zoneBean.number);
    }

    @Override
    protected void initView() {
        beepSoundVibrateUtils = new BeepSoundVibrateUtils(this);

        binding.etBzth.setOnClickListener(this::onViewClicked);
        binding.etJjm.setOnClickListener(this::onViewClicked);
        binding.etJcm.setOnClickListener(this::onViewClicked);
        binding.etJd.setOnClickListener(this::onViewClicked);
        binding.etSfbs.setOnClickListener(this::onViewClicked);
        binding.etJcyj.setOnClickListener(this::onViewClicked);
        binding.etQdsjz.setOnClickListener(this::onViewClicked);
        binding.btnClear.setOnClickListener(this::onViewClicked);
        binding.btnReturn.setOnClickListener(this::onViewClicked);

        color333 = ContextCompat.getColor(this, R.color.color333);
        color999 = ContextCompat.getColor(this, R.color.color999);
        colorLink = ContextCompat.getColor(this, R.color.color4B92F8);

        initData();
    }

    private void initData() {
        //开始检测，获取上次存储的配置，检测参数可修改
        String strZoneBean = SPUtils.getInstance().getString(StaticConstant.SP_REBOUND_LAST_CONFIG);
        if (zoneBean.rebounderZoneBean == null) {
            if (!TextUtils.isEmpty(strZoneBean)) {
                zoneBean.rebounderZoneBean = new Gson().fromJson(strZoneBean, new TypeToken<RebounderZoneBean>() {
                }.getType());
                zoneBean.rebounderZoneBean.zoneCount = 1;
                zoneBean.rebounderZoneBean.strZoneList = "";

                detectionStandardId = zoneBean.rebounderZoneBean.detectionStandard;
                setTestingConfig();
            } else {
                zoneBean.rebounderZoneBean = new RebounderZoneBean();
                zoneBean.rebounderZoneBean.zoneCount = 1;
                binding.etBzth.setText("");
                binding.etBzth.setTag(null);
                binding.etJcm.setText("");
                detectionSurfaceId = 0;
                binding.etJd.setText("");
                detectionAngleId = 0;
                binding.etSfbs.setText("");
                detectionPumpingId = -1;
                binding.etQdsjz.setText("");
                binding.etJcyj.setText(StaticConstant.detectionStandard.get(0));
                detectionStandardId = 1;
                setTestingConfig();
            }
        } else {
            //重新进入：渲染已保存的配置、回弹值和结果
            detectionStandardId = zoneBean.rebounderZoneBean.detectionStandard > 0 ? zoneBean.rebounderZoneBean.detectionStandard : 1;
            detectionPumpingId = zoneBean.rebounderZoneBean.isPumping;
            detectionSurfaceId = zoneBean.rebounderZoneBean.detectionSurface;
            detectionAngleId = zoneBean.rebounderZoneBean.detectionAngle;
            pouringSurfaceId = zoneBean.rebounderZoneBean.pouringSurface;
            //设置rebounderConfigBean和rConfigBean（按已保存的pumping选择）
            String strName = StaticConstant.detectionStandard.get(detectionStandardId - 1);
            rebounderConfigBean = new RebounderConfigBean();
            for (int i = 0; i < StaticConstant.getRebounderConfigBeanList().size(); i++) {
                if (TextUtils.equals(StaticConstant.getRebounderConfigBeanList().get(i).curve, strName)) {
                    rebounderConfigBean = StaticConstant.getRebounderConfigBeanList().get(i);
                    break;
                }
            }
            int pumpingIdx = detectionPumpingId;
            if (pumpingIdx < 0 || pumpingIdx >= rebounderConfigBean.rConfigBeanList.size()) {
                pumpingIdx = 0;
                detectionPumpingId = rebounderConfigBean.rConfigBeanList.get(0).pumping;
            }
            rConfigBean = rebounderConfigBean.rConfigBeanList.get(pumpingIdx);
            //填充EditText
            binding.etJcyj.setText(StaticConstant.detectionStandard.get(detectionStandardId - 1));
            binding.etSfbs.setText(StaticConstant.detectionPumping.get(detectionPumpingId));
            binding.etJcm.setText(StaticConstant.detectionSurface.get(detectionSurfaceId - 1));
            binding.etJd.setText(StaticConstant.getDetectionAngle(detectionStandardId).get(detectionAngleId - 1) + "°");
            double carb = zoneBean.rebounderZoneBean.detectionStandardCarbonization;
            binding.etBzth.setText(carb + "mm");
            binding.etBzth.setTag(carb);
            binding.etJjm.setText(StaticConstant.pouringSurface.get(pouringSurfaceId));
            binding.etQdsjz.setText(TextUtils.isEmpty(zoneBean.rebounderZoneBean.concreteStrengthDesign) ? "" : zoneBean.rebounderZoneBean.concreteStrengthDesign);
            binding.etJcm.setTextColor(rConfigBean.isSurface ? color333 : color999);
            binding.etJd.setTextColor(rConfigBean.isAngle ? color333 : color999);
            binding.etBzth.setTextColor(rConfigBean.isCar ? color333 : color999);
            binding.etSfbs.setTextColor(rebounderConfigBean.isPumping ? color333 : color999);
            binding.layoutJjm.setVisibility((detectionStandardId == 5 && detectionPumpingId == 1) ? View.VISIBLE : View.GONE);
            //加载已存测点数据
            if (!TextUtils.isEmpty(zoneBean.rebounderZoneBean.strZoneList)) {
                testingList.clear();
                testingList.addAll(new Gson().fromJson(zoneBean.rebounderZoneBean.strZoneList, new TypeToken<List<RebounderBean>>() {
                }.getType()));
            }
        }
        initRecyclerView();
        testCountForArea = detectionStandardId == 28 ? 10 : 16;
        refreshResultUI();
    }

    private void initRecyclerView() {
        binding.mRecyclerView.setLayoutManager(new GridLayoutManager(this, 4));
        testingListAdapter2 = new TestingListAdapter2();
        binding.mRecyclerView.setAdapter(testingListAdapter2);
        testingListAdapter2.setEmptyView(this);
    }

    public void onViewClicked(View view) {
        String currentContent;
        if (view.getId() == R.id.et_bzth) {
            if (detectionStandardId == 0) {
                ToastUtils.showShort("请先选择检测依据");
                return;
            }
            if (!rConfigBean.isCar) {
                return;
            }
            currentContent = binding.etBzth.getText().toString();
            currentContent = TextUtils.isEmpty(currentContent) ? "" : currentContent.substring(0, currentContent.length() - 2);
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "mm", StaticConstant.getDetectionStandardCarbonization(detectionStandardId), currentContent, position -> {
                binding.etBzth.setText(StaticConstant.getDetectionStandardCarbonization(detectionStandardId).get(position) + "mm");
                binding.etBzth.setTag(Double.parseDouble(StaticConstant.getDetectionStandardCarbonization(detectionStandardId).get(position)));
                zoneBean.rebounderZoneBean.detectionStandardCarbonization = (double) binding.etBzth.getTag();
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_jjm) {
            if (detectionStandardId == 0) {
                ToastUtils.showShort("请先选择检测依据");
                return;
            }
            currentContent = binding.etJjm.getText().toString();
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "", StaticConstant.pouringSurface, currentContent, position -> {
                binding.etJjm.setText(StaticConstant.pouringSurface.get(position));
                pouringSurfaceId = position;
                setJJM();
                zoneBean.rebounderZoneBean.pouringSurface = pouringSurfaceId;
                zoneBean.rebounderZoneBean.detectionSurface = detectionSurfaceId;
                zoneBean.rebounderZoneBean.detectionAngle = detectionAngleId;
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_jcm) {
            if (detectionStandardId == 0) {
                ToastUtils.showShort("请先选择检测依据");
                return;
            }
            if (!rConfigBean.isSurface) {
                return;
            }
            if (detectionStandardId == 5 && pouringSurfaceId == 1) {
                return;
            }
            currentContent = binding.etJcm.getText().toString();
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "", StaticConstant.detectionSurface, currentContent, position -> {
                binding.etJcm.setText(StaticConstant.detectionSurface.get(position));
                detectionSurfaceId = position + 1;
                zoneBean.rebounderZoneBean.detectionSurface = detectionSurfaceId;
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_jd) {
            if (detectionStandardId == 0) {
                ToastUtils.showShort("请先选择检测依据");
                return;
            }
            if (!rConfigBean.isAngle) {
                return;
            }
            if (detectionStandardId == 5 && pouringSurfaceId == 1) {
                return;
            }
            currentContent = binding.etJd.getText().toString();
            currentContent = TextUtils.isEmpty(currentContent) ? "" : currentContent.substring(0, currentContent.length() - 1);
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "°", StaticConstant.getDetectionAngle(detectionStandardId), currentContent, position -> {
                binding.etJd.setText(StaticConstant.getDetectionAngle(detectionStandardId).get(position) + "°");
                detectionAngleId = position + 1;
                zoneBean.rebounderZoneBean.detectionAngle = detectionAngleId;
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_sfbs) {
            if (detectionStandardId == 0) {
                ToastUtils.showShort("请先选择检测依据");
                return;
            }
            if (!rebounderConfigBean.isPumping) {
                return;
            }
            currentContent = binding.etSfbs.getText().toString();
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "", StaticConstant.detectionPumping, currentContent, position -> {
                binding.etSfbs.setText(StaticConstant.detectionPumping.get(position));
                detectionPumpingId = position;
                rConfigBean = rebounderConfigBean.rConfigBeanList.get(position);
                setTestingConfig1();
                zoneBean.rebounderZoneBean.isPumping = detectionPumpingId;
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_jcyj) {
            currentContent = binding.etJcyj.getText().toString();
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "", StaticConstant.detectionStandard, currentContent, position -> {
                binding.etJcyj.setText(StaticConstant.detectionStandard.get(position));
                detectionStandardId = position + 1;
                setTestingConfig();
                zoneBean.rebounderZoneBean.detectionStandard = detectionStandardId;
                testCountForArea = detectionStandardId == 28 ? 10 : 16;
                refreshResultUI();
            });
        } else if (view.getId() == R.id.et_qdsjz) {
            currentContent = binding.etQdsjz.getText().toString();
            OptionsPickerViewUtils.showSingleColumnPickerView(this, "请选择", "", StaticConstant.concreteStrengthDesign, currentContent, position -> {
                binding.etQdsjz.setText(StaticConstant.concreteStrengthDesign.get(position));
                zoneBean.rebounderZoneBean.concreteStrengthDesign = binding.etQdsjz.getText().toString();
            });
        } else if (view.getId() == R.id.btn_clear) {
            showClearHint();
        } else if (view.getId() == R.id.btn_return) {
            showBackHint();
        }
    }

    private void setTestingConfig() {
        String strName = StaticConstant.detectionStandard.get(detectionStandardId - 1);
        rebounderConfigBean = new RebounderConfigBean();
        for (int i = 0; i < StaticConstant.getRebounderConfigBeanList().size(); i++) {
            if (TextUtils.equals(StaticConstant.getRebounderConfigBeanList().get(i).curve, strName)) {
                rebounderConfigBean = StaticConstant.getRebounderConfigBeanList().get(i);
                break;
            }
        }
        rConfigBean = rebounderConfigBean.rConfigBeanList.get(0);
        setTestingConfig1();
    }

    private void setTestingConfig1() {
        detectionPumpingId = rConfigBean.pumping;
        detectionSurfaceId = rConfigBean.surface;
        detectionAngleId = rConfigBean.angle;
        binding.etSfbs.setText(StaticConstant.detectionPumping.get(detectionPumpingId));
        binding.etJcm.setText(StaticConstant.detectionSurface.get(detectionSurfaceId - 1));
        binding.etJd.setText(StaticConstant.getDetectionAngle(detectionStandardId).get(detectionAngleId - 1) + "°");
        binding.etBzth.setText("0mm");
        binding.etBzth.setTag(0.0);
        binding.etJcm.setTextColor(rConfigBean.isSurface ? color333 : color999);
        binding.etJd.setTextColor(rConfigBean.isAngle ? color333 : color999);
        binding.etBzth.setTextColor(rConfigBean.isCar ? color333 : color999);
        binding.etSfbs.setTextColor(rebounderConfigBean.isPumping ? color333 : color999);
        if (detectionStandardId == 5 && detectionPumpingId == 1) {
            binding.layoutJjm.setVisibility(View.VISIBLE);
        } else {
            binding.layoutJjm.setVisibility(View.GONE);
            pouringSurfaceId = 0;
        }
        binding.etJjm.setText(StaticConstant.pouringSurface.get(pouringSurfaceId));
        //同步到zoneBean
        zoneBean.rebounderZoneBean.detectionStandard = detectionStandardId;
        zoneBean.rebounderZoneBean.isPumping = detectionPumpingId;
        zoneBean.rebounderZoneBean.detectionSurface = detectionSurfaceId;
        zoneBean.rebounderZoneBean.detectionAngle = detectionAngleId;
        zoneBean.rebounderZoneBean.pouringSurface = pouringSurfaceId;
        zoneBean.rebounderZoneBean.detectionStandardCarbonization = (double) binding.etBzth.getTag();
    }

    private void setJJM() {
        if (pouringSurfaceId == 1) {
            detectionSurfaceId = 3;
            detectionAngleId = 1;
            binding.etJcm.setText(StaticConstant.detectionSurface.get(detectionSurfaceId - 1));
            binding.etJd.setText(StaticConstant.getDetectionAngle(detectionStandardId).get(detectionAngleId - 1) + "°");
            binding.etJcm.setTextColor(color999);
            binding.etJd.setTextColor(color999);
        } else {
            detectionSurfaceId = rConfigBean.surface;
            detectionAngleId = rConfigBean.angle;
            binding.etJcm.setText(StaticConstant.detectionSurface.get(detectionSurfaceId - 1));
            binding.etJd.setText(StaticConstant.getDetectionAngle(detectionStandardId).get(detectionAngleId - 1) + "°");
            binding.etJcm.setTextColor(rConfigBean.isSurface ? color333 : color999);
            binding.etJd.setTextColor(rConfigBean.isAngle ? color333 : color999);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            showBackHint();
        }
        return super.onKeyDown(keyCode, event);
    }

    private void showBackHint() {
        final StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        if (!testingList.isEmpty()) {
            //已收满并保存，直接退出
            new Handler(Looper.getMainLooper()).postDelayed(this::finish, 200);
        } else {
            //未收满，确认退出后不保存并清空回弹
            styleAlertDialog.setContent("检测未完成，确定退出回弹检测？").setLeftButton("取消", v -> styleAlertDialog.dismiss()).setRightButton("确定", v -> {
                styleAlertDialog.dismiss();
                tempList.clear();
                if (testingListAdapter2 != null) {
                    testingListAdapter2.submitList(new ArrayList<>());
                }
                zoneBean.rebounderZoneBean = null;
                GreenDaoHelper.getDaoSession(this).getZoneBeanDao().insertOrReplace(zoneBean);
                finish();
            }).show();
        }
    }

    private void showClearHint() {
        final StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        styleAlertDialog.setContent("确定清空回弹数据？").setLeftButton("取消", v -> styleAlertDialog.dismiss()).setRightButton("确定", v -> {
            styleAlertDialog.dismiss();
            clearData();
        }).show();
    }

    private void clearData() {
        testingList.clear();
        tempList.clear();
        RebounderZoneBean r = zoneBean.rebounderZoneBean;
        r.zoneCount = 0;
        r.strMin = null;
        r.strAverage = null;
        r.strStdDev = null;
        r.strPresumption = null;
        r.min = 0;
        r.average = 0;
        r.stdDev = 0;
        r.presumption = 0;
        r.strZoneList = "";
        r.startTime = null;
        GreenDaoHelper.getDaoSession(this).getZoneBeanDao().insertOrReplace(zoneBean);
        SPUtils.getInstance().put(StaticConstant.SP_REBOUND_LAST_CONFIG, new Gson().toJson(r));
        refreshResultUI();
        ToastUtils.showShort("已清空");
    }

    @Override
    protected String getBluetoothMac() {
        return SPUtils.getInstance().getString(StaticConstant.SP_REBOUND_BLE_MAC);
    }

    @Override
    protected boolean isReboundDevice() {
        return true;
    }

    @Override
    protected void onBluetoothDataReceived(byte[] data) {
        if (!isShow) {
            return;
        }
        String string = StringUtils.byteArraytoHex(data);
        notifyRefreshData(string);
    }

    @Override
    protected void onBluetoothConnectionChanged(boolean connected) {
        progressiveDialog.dismiss();
    }

    @SuppressLint("NotifyDataSetChanged")
    private void notifyRefreshData(String string) {
        //蓝牙数据格式5 字节，统一取 array[2] 作为回弹值
        String[] array = string.split(" ");
        if (array.length != 5) {
            return;
        }
        //有且只有一个测区，已收满则不再接收
        if (!testingList.isEmpty()) {
            return;
        }
        int reboundValue = BytesConversion.hex2decimal(array[2]);
        beepSoundVibrateUtils.playBeepSoundAndVibrate();
        tempList.add(reboundValue);
        testingListAdapter2.submitList(new ArrayList<>(tempList));
        //收满一个测区即计算并保存
        if (tempList.size() >= testCountForArea) {
            completeZone();
        }
    }

    private void completeZone() {
        //参数校验
        if (detectionSurfaceId == 0 || binding.etBzth.getTag() == null || detectionAngleId == 0 || detectionPumpingId == -1 || detectionStandardId == 0) {
            ToastUtils.showShort("请填写完整参数信息");
            return;
        }
        //同步配置
        zoneBean.rebounderZoneBean.detectionStandardCarbonization = (double) binding.etBzth.getTag();
        zoneBean.rebounderZoneBean.pouringSurface = pouringSurfaceId;
        zoneBean.rebounderZoneBean.detectionSurface = detectionSurfaceId;
        zoneBean.rebounderZoneBean.detectionAngle = detectionAngleId;
        zoneBean.rebounderZoneBean.isPumping = detectionPumpingId;
        zoneBean.rebounderZoneBean.detectionStandard = detectionStandardId;
        zoneBean.rebounderZoneBean.concreteStrengthDesign = binding.etQdsjz.getText().toString();
        zoneBean.rebounderZoneBean.startTime = StringUtils.getTime();
        zoneBean.rebounderZoneBean.zoneCount = 1;
        //创建测区
        RebounderBean rebounderBean = new RebounderBean(zoneBean.rebounderZoneBean.pouringSurface, zoneBean.rebounderZoneBean.detectionSurface, zoneBean.rebounderZoneBean.detectionAngle, zoneBean.rebounderZoneBean.isPumping, zoneBean.rebounderZoneBean.detectionStandardCarbonization, zoneBean.rebounderZoneBean.b, zoneBean.rebounderZoneBean.detectionStandard, OtherUtils.deepCopy(tempList), new ArrayList<>());
        testingList.add(rebounderBean);
        tempList.clear();
        //计算
        RebounderUtils.calculate(testingList, zoneBean.rebounderZoneBean);
        zoneBean.rebounderZoneBean.strZoneList = new Gson().toJson(testingList);
        //保存
        GreenDaoHelper.getDaoSession(this).getZoneBeanDao().insertOrReplace(zoneBean);
        SPUtils.getInstance().put(StaticConstant.SP_REBOUND_LAST_CONFIG, new Gson().toJson(zoneBean.rebounderZoneBean));
        //刷新UI
        refreshResultUI();
        ToastUtils.showShort("测试完成");
    }

    private void refreshResultUI() {
        if (zoneBean == null || zoneBean.rebounderZoneBean == null) {
            return;
        }
        RebounderZoneBean r = zoneBean.rebounderZoneBean;
        //参数行
        binding.tvStandard.setText(ViewUtils.setTextColor("检测依据：", getStandardText(), colorLink));
        binding.tvCarbonization.setText(ViewUtils.setTextColor("碳  化  值：", getSafeStr(r.detectionStandardCarbonization + "", "mm"), colorLink));
        binding.tvSurface.setText(ViewUtils.setTextColor("检  测  面：", getSurfaceText(), colorLink));
        binding.tvAngle.setText(ViewUtils.setTextColor("角        度：", getAngleText(), colorLink));
        binding.tvIsPumping.setText(ViewUtils.setTextColor("是否泵送：", getIsPumpingText(), colorLink));
        binding.tvTime.setText("检测时间：" + getSafeStr(r.startTime));
        //结果行
        binding.tvMin.setText("强度最小值：" + getSafeStr(r.strMin, "MPa"));
        binding.tvAverage.setText("强度平均值：" + getSafeStr(r.strAverage, "MPa"));
        binding.tvStandardDeviation.setText("标    准    差：" + getSafeStr(r.strStdDev, "MPa"));
        binding.tvEstimated.setText("强度推定值：" + getSafeStr(r.strPresumption, "MPa"));
        binding.tvAreaNumber.setText("当前测区：" + (testingList.isEmpty() ? 0 : 1) + "/1");
        //山东变异系数
        switch (r.detectionStandard) {
            case 7:
            case 8:
            case 9:
            case 10:
            case 28:
                binding.tvVariation.setVisibility(View.VISIBLE);
                if (TextUtils.equals("--", r.strStdDev) || TextUtils.equals("--", r.strAverage)) {
                    binding.tvVariation.setText("变异系数：--");
                } else if (r.average != 0) {
                    double variation = StringUtils.getRounding(r.stdDev / r.average, 2);
                    binding.tvVariation.setText("变异系数：" + variation);
                } else {
                    binding.tvVariation.setText("变异系数：--");
                }
                break;
            default:
                binding.tvVariation.setVisibility(View.GONE);
                break;
        }
        //河北浇筑面
        if (r.detectionStandard == 5 && r.isPumping == 1) {
            binding.tvPouringSurface.setVisibility(View.VISIBLE);
            binding.tvPouringSurface.setText(ViewUtils.setTextColor("浇  筑  面：", StaticConstant.pouringSurface.get(r.pouringSurface), colorLink));
        } else {
            binding.tvPouringSurface.setVisibility(View.GONE);
        }
        //测区统计
        if (testingList.isEmpty()) {
            binding.tvTitle1.setText("平均值: --");
            binding.tvTitle2.setText("角度修正: --");
            binding.tvTitle3.setText("面修正: --");
            binding.tvTitle4.setText("b: --");
            binding.tvTitle5.setText("强度值: --");
            testingListAdapter2.submitList(new ArrayList<>(tempList));
        } else {
            RebounderBean bean = testingList.get(0);
            binding.tvTitle1.setText("平均值: " + bean.average);
            binding.tvTitle2.setText("角度修正: " + bean.calAngle);
            binding.tvTitle3.setText("面修正: " + bean.calSurface);
            binding.tvTitle4.setText("b: " + bean.b);
            binding.tvTitle5.setText("强度值: " + bean.strCar + "MPa");
            testingListAdapter2.submitList(new ArrayList<>(bean.testNumber));
        }
    }

    private String getSurfaceText() {
        int idx = zoneBean.rebounderZoneBean.detectionSurface - 1;
        if (idx >= 0 && idx < StaticConstant.detectionSurface.size()) {
            return StaticConstant.detectionSurface.get(idx);
        }
        return "--";
    }

    private String getAngleText() {
        int idx = zoneBean.rebounderZoneBean.detectionAngle - 1;
        List<String> angles = StaticConstant.getDetectionAngle(zoneBean.rebounderZoneBean.detectionStandard);
        if (idx >= 0 && idx < angles.size()) {
            return angles.get(idx) + "°";
        }
        return "--";
    }

    private String getStandardText() {
        int idx = zoneBean.rebounderZoneBean.detectionStandard - 1;
        if (idx >= 0 && idx < StaticConstant.detectionStandard.size()) {
            return StaticConstant.detectionStandard.get(idx);
        }
        return "--";
    }

    private String getIsPumpingText() {
        if (zoneBean.rebounderZoneBean.isPumping >= 0 && zoneBean.rebounderZoneBean.isPumping < StaticConstant.detectionPumping.size()) {
            return StaticConstant.detectionPumping.get(zoneBean.rebounderZoneBean.isPumping);
        }
        return "--";
    }

    private String getSafeStr(String value) {
        return TextUtils.isEmpty(value) ? "--" : value;
    }

    private String getSafeStr(String value, String suffix) {
        return TextUtils.isEmpty(value) ? "--" : value + suffix;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        beepSoundVibrateUtils.clear();
    }
}
