package com.example.gtj_f230_rebound_corrosion.base.activity.data;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.ListPopupWindow;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.blackhao.utillibrary.usbHelper.USBBroadCastReceiver;
import com.blackhao.utillibrary.usbHelper.UsbHelper;
import com.blankj.utilcode.util.SPUtils;
import com.blankj.utilcode.util.SizeUtils;
import com.blankj.utilcode.util.ToastUtils;
import com.example.gtj_f230_rebound_corrosion.R;
import com.example.gtj_f230_rebound_corrosion.StaticConstant;
import com.example.gtj_f230_rebound_corrosion.base.activity.BaseActivity;
import com.example.gtj_f230_rebound_corrosion.base.adapter.DataProjectListAdapter;
import com.example.gtj_f230_rebound_corrosion.base.adapter.ZoneListAdapter;
import com.example.gtj_f230_rebound_corrosion.base.assessment.AssessmentEngine;
import com.example.gtj_f230_rebound_corrosion.base.model.CorrosionZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.model.F230ZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.model.ProjectBean;
import com.example.gtj_f230_rebound_corrosion.base.model.RebounderZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.model.ZoneBean;
import com.example.gtj_f230_rebound_corrosion.base.storage.GreenDaoHelper;
import com.example.gtj_f230_rebound_corrosion.base.utils.DeleteFileUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.OtherUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.RecycleBinUtils;
import com.example.gtj_f230_rebound_corrosion.base.utils.StringUtils;
import com.example.gtj_f230_rebound_corrosion.base.view.StyleAlertDialog;
import com.example.gtj_f230_rebound_corrosion.corrosion.model.CorrosionBean;
import com.example.gtj_f230_rebound_corrosion.databinding.ActDataManagerBinding;
import com.example.gtj_f230_rebound_corrosion.f230.model.WidthBean;
import com.example.gtj_f230_rebound_corrosion.functions.database.greenDao.db.ZoneBeanDao;
import com.example.gtj_f230_rebound_corrosion.rebound.model.RebounderBean;
import com.example.gtj_f230_rebound_corrosion.thickness.model.Rebar240ZoneBean;
import com.github.mjdev.libaums.UsbMassStorageDevice;
import com.google.gson.Gson;
import com.orhanobut.logger.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * 数据管理
 */
@SuppressLint("SetTextI18n")
public class DataManagerActivity extends BaseActivity<ActDataManagerBinding> {
    private DataProjectListAdapter projectListAdapter;
    private ProjectBean projectBean;
    private ZoneListAdapter zoneListAdapter;
    private ZoneBean zoneBean;
    private final Set<Long> treatZoneIdSet = new HashSet<>();

    //当前显示的对话框，避免页面销毁后 WindowLeaked / BadTokenException
    private StyleAlertDialog currentDialog;
    //回收站下拉框
    private ListPopupWindow recycleBinWindow;

    @Override
    protected ActDataManagerBinding getBinding() {
        return ActDataManagerBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initLabel() {
        initBatteryReceiver(binding.navigationBar);
        initDeviceStatusExecutor(binding.navigationBar);

        binding.navigationBar.setTitleText("数据管理");
    }

    @Override
    protected void initView() {
        initUsbHelper();
        setProjectRecyclerView();
        setZoneRecyclerView();
        queryPageListProject();

        binding.btnOpen.setOnClickListener(this::onViewClicked);
        binding.btnUpload.setOnClickListener(this::onViewClicked);
        binding.btnExport.setOnClickListener(this::onViewClicked);
        binding.btnDelete.setOnClickListener(this::onViewClicked);
        binding.btnRecycle.setOnClickListener(this::onViewClicked);
        binding.btnReturn.setOnClickListener(this::onViewClicked);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void setProjectRecyclerView() {
        binding.recyclerViewProject.setLayoutManager(new LinearLayoutManager(this));
        projectListAdapter = new DataProjectListAdapter(this);
        binding.recyclerViewProject.setAdapter(projectListAdapter);
        projectListAdapter.addOnItemChildClickListener(R.id.textView, (adapter, view, position) -> {
            List<ProjectBean> items = projectListAdapter.getItems();
            if (position < 0 || position >= items.size()) {
                return;
            }
            ProjectBean project = items.get(position);
            if (project == null) {
                return;
            }
            for (ProjectBean bean : items) {
                if (bean != null) {
                    bean.isSelected_open = false;
                }
            }
            project.isSelected_open = true;
            projectListAdapter.notifyDataSetChanged();
            projectBean = project;
            //清空detail
            zoneBean = null;
            refreshTextView(false);
            //搜索zoneList
            queryShowZoneList();
        });
        projectListAdapter.addOnItemChildClickListener(R.id.imageView, (adapter, view, position) -> {
            List<ProjectBean> items = projectListAdapter.getItems();
            if (position < 0 || position >= items.size()) {
                return;
            }
            ProjectBean project = items.get(position);
            if (project == null || project.id == null) {
                return;
            }
            boolean flag = !project.isSelected_treat;
            project.isSelected_treat = flag;
            projectListAdapter.notifyDataSetChanged();
            queryTreatZoneList(project);
            List<ZoneBean> zoneItems = zoneListAdapter.getItems();
            if (!zoneItems.isEmpty() && zoneItems.get(0) != null && zoneItems.get(0).projectId == project.id) {
                for (ZoneBean bean : zoneItems) {
                    if (bean != null) {
                        bean.isSelected_treat = flag;
                    }
                }
                zoneListAdapter.notifyDataSetChanged();
            }
        });
    }

    @SuppressLint("NotifyDataSetChanged")
    private void setZoneRecyclerView() {
        binding.recyclerViewZone.setLayoutManager(new LinearLayoutManager(this));
        zoneListAdapter = new ZoneListAdapter(this);
        binding.recyclerViewZone.setAdapter(zoneListAdapter);
        zoneListAdapter.addOnItemChildClickListener(R.id.textView, (adapter, view, position) -> {
            List<ZoneBean> items = zoneListAdapter.getItems();
            if (position < 0 || position >= items.size()) {
                return;
            }
            ZoneBean zone = items.get(position);
            if (zone == null) {
                return;
            }
            for (ZoneBean bean : items) {
                if (bean != null) {
                    bean.isSelected_open = false;
                }
            }
            zone.isSelected_open = true;
            zoneListAdapter.notifyDataSetChanged();
            zoneBean = zone;
            //显示detail
            refreshTextView(true);
        });
        zoneListAdapter.addOnItemChildClickListener(R.id.imageView, (adapter, view, position) -> {
            List<ZoneBean> items = zoneListAdapter.getItems();
            if (position < 0 || position >= items.size()) {
                return;
            }
            ZoneBean zone = items.get(position);
            if (zone == null || zone.id == null) {
                return;
            }
            boolean flag = !zone.isSelected_treat;
            zone.isSelected_treat = flag;
            zoneListAdapter.notifyDataSetChanged();
            if (flag) {
                treatZoneIdSet.add(zone.id);
            } else {
                treatZoneIdSet.remove(zone.id);
            }
            //按 id 定位所属工程，避免使用可能越界的下标
            ProjectBean parent = findProjectById(zone.projectId);
            if (parent != null) {
                boolean isUnSelected = items.isEmpty();
                for (ZoneBean bean : items) {
                    if (bean != null && !bean.isSelected_treat) {
                        isUnSelected = true;
                        break;
                    }
                }
                parent.isSelected_treat = !isUnSelected;
                projectListAdapter.notifyDataSetChanged();
            }
        });
    }

    @SuppressLint("NotifyDataSetChanged")
    public void queryPageListProject() {
        Set<Long> recycledProjectIds = RecycleBinUtils.getRecycledProjectIds();
        List<ProjectBean> showList = new ArrayList<>();
        List<ProjectBean> projectBeanList = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().loadAll();
        if (projectBeanList != null) {
            for (ProjectBean bean : projectBeanList) {
                if (bean == null || bean.id == null) {
                    continue;
                }
                //回收站中的工程不显示
                if (recycledProjectIds.contains(bean.id)) {
                    continue;
                }
                bean.isSelected_open = false;
                bean.isSelected_treat = false;
                showList.add(bean);
            }
        }
        projectListAdapter.submitList(showList);
        //当前选中的工程可能已进回收站或被彻底删除，必须重置，避免后续使用失效对象
        ProjectBean selected = findProjectById(projectBean == null ? null : projectBean.id);
        if (selected == null) {
            projectBean = null;
            zoneBean = null;
            zoneListAdapter.submitList(new ArrayList<>());
            refreshTextView(false);
        } else {
            projectBean = selected;
            selected.isSelected_open = true;
            projectListAdapter.notifyDataSetChanged();
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void queryShowZoneList() {
        if (projectBean == null || projectBean.id == null) {
            zoneListAdapter.submitList(new ArrayList<>());
            zoneBean = null;
            refreshTextView(false);
            return;
        }
        Set<Long> recycledZoneIds = RecycleBinUtils.getRecycledZoneIds();
        List<ZoneBean> showList = new ArrayList<>();
        List<ZoneBean> zoneBeanList = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().queryBuilder()
                .where(ZoneBeanDao.Properties.ProjectId.eq(projectBean.id)).list();
        if (zoneBeanList != null) {
            for (ZoneBean bean : zoneBeanList) {
                if (bean == null || bean.id == null) {
                    continue;
                }
                //回收站中的构件不显示
                if (recycledZoneIds.contains(bean.id)) {
                    continue;
                }
                bean.isSelected_open = false;
                bean.isSelected_treat = treatZoneIdSet.contains(bean.id);
                showList.add(bean);
            }
        }
        zoneListAdapter.submitList(showList);
        ZoneBean selected = findZoneById(zoneBean == null ? null : zoneBean.id);
        if (selected == null) {
            zoneBean = null;
            refreshTextView(false);
        } else {
            zoneBean = selected;
            selected.isSelected_open = true;
            zoneListAdapter.notifyDataSetChanged();
            refreshTextView(true);
        }
    }

    private void refreshTextView(boolean flagShow) {
        if (flagShow && zoneBean != null) {
            binding.tvDetail.setText(getStringBuilder());
        } else {
            binding.tvDetail.setText("");
        }
    }

    @NonNull
    private StringBuilder getStringBuilder() {
        StringBuilder sbd = new StringBuilder();
        sbd.append("工程名称：").append(safeText(projectBean == null ? null : projectBean.name))
                .append("\n工程地址：").append(safeText(projectBean == null ? null : projectBean.address))
                .append("\n检测时间：").append(getZoneTime(zoneBean))
                .append("\n构件编号：").append(safeText(zoneBean == null ? null : zoneBean.number))
                .append("\n构件备注：").append(safeText(zoneBean == null ? null : zoneBean.remark))
                .append("\n缝宽测点：").append(zoneBean == null || zoneBean.f230ZoneBean == null ? 0 : zoneBean.f230ZoneBean.zoneCount)
                .append("\n回弹测点：").append(zoneBean == null || zoneBean.rebounderZoneBean == null ? 0 : zoneBean.rebounderZoneBean.zoneCount);
        if (TextUtils.equals(StaticConstant.APP_TYPE_DEFAULT, StaticConstant.APP_CORROSION)) {
            sbd.append("\n锈蚀测点：").append(zoneBean == null || zoneBean.corrosionZoneBean == null ? 0 : zoneBean.corrosionZoneBean.zoneCount);
        } else {
            sbd.append("\n保护层厚度测点：").append(zoneBean == null ? 0 : zoneBean.thicknessCount);
        }
        return sbd;
    }

    /**
     * 取该构件最早的检测时间，时间格式：yyyy-MM-dd HH:mm:ss（可直接按字符串比较大小）
     */
    private String getZoneTime(ZoneBean bean) {
        if (bean == null) {
            return "未记录";
        }
        String time = "";
        if (bean.f230ZoneBean != null) {
            time = earlierTime(time, bean.f230ZoneBean.startTime);
        }
        if (bean.rebounderZoneBean != null) {
            time = earlierTime(time, bean.rebounderZoneBean.startTime);
        }
        if (bean.corrosionZoneBean != null) {
            time = earlierTime(time, bean.corrosionZoneBean.startTime);
        }
        if (TextUtils.isEmpty(time) && bean.thicknessId > 0) {
            try {
                Rebar240ZoneBean rebarZoneBean = GreenDaoHelper.getDaoSession(this).getRebar240ZoneBeanDao().load(bean.thicknessId);
                if (rebarZoneBean != null) {
                    time = earlierTime(time, rebarZoneBean.startTime);
                }
            } catch (Exception e) {
                Logger.e("读取保护层厚度检测时间失败", e);
            }
        }
        return TextUtils.isEmpty(time) ? "未记录" : time;
    }

    private String earlierTime(String time1, String time2) {
        if (TextUtils.isEmpty(time1)) {
            return TextUtils.isEmpty(time2) ? "" : time2;
        }
        if (TextUtils.isEmpty(time2)) {
            return time1;
        }
        return time1.compareTo(time2) <= 0 ? time1 : time2;
    }

    private String safeText(String text) {
        return TextUtils.isEmpty(text) ? "" : text;
    }

    public void queryTreatZoneList(ProjectBean projectBean) {
        if (projectBean == null || projectBean.id == null) {
            return;
        }
        List<ZoneBean> zoneBeanList = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().queryBuilder()
                .where(ZoneBeanDao.Properties.ProjectId.eq(projectBean.id)).list();
        if (zoneBeanList == null) {
            return;
        }
        Set<Long> recycledZoneIds = RecycleBinUtils.getRecycledZoneIds();
        boolean flag = projectBean.isSelected_treat;
        for (ZoneBean bean : zoneBeanList) {
            if (bean == null || bean.id == null || recycledZoneIds.contains(bean.id)) {
                continue;
            }
            if (flag) {
                treatZoneIdSet.add(bean.id);
            } else {
                treatZoneIdSet.remove(bean.id);
            }
        }
    }

    private ProjectBean findProjectById(Long projectId) {
        if (projectId == null || projectListAdapter == null) {
            return null;
        }
        for (ProjectBean bean : projectListAdapter.getItems()) {
            if (bean != null && projectId.equals(bean.id)) {
                return bean;
            }
        }
        return null;
    }

    private ZoneBean findZoneById(Long zoneId) {
        if (zoneId == null || zoneListAdapter == null) {
            return null;
        }
        for (ZoneBean bean : zoneListAdapter.getItems()) {
            if (bean != null && zoneId.equals(bean.id)) {
                return bean;
            }
        }
        return null;
    }

    public void onViewClicked(View view) {
        OtherUtils.hideKeyboard(this);
        int viewId = view.getId();
        if (viewId == R.id.btn_open) {
            openZoneDetails();
        } else if (viewId == R.id.btn_upload) {
            generateMockAssessmentData();
        } else if (viewId == R.id.btn_export) {
            exportData();
        } else if (viewId == R.id.btn_delete) {
            deleteCheckedItems();
        } else if (viewId == R.id.btn_recycle) {
            showRecycleBinWindow();
        } else if (viewId == R.id.btn_return) {
            dismissRecycleBinWindow();
            dismissCurrentDialog();
            finish();
        }
    }

    //---------------------模拟数据（评估展示用）--------------------------
    private static final String MOCK_PROJECT_NAME = "综合评估演示工程";

    /**
 * 构造一套覆盖评估测试场景的模拟数据并入库，用于综合评估展示：
 * 1.裂缝宽度分级（BR-01）：未检出＝Ⅰ、0.2mm 边界＝Ⅱ、0.3mm 边界＝Ⅲ、＞0.3mm＝Ⅳ，附加纵向裂缝/裂缝长度；
 * 2.强度比 q 分级（BR-02a）：q≥100%＝Ⅰ、95%≤q＜100%＝Ⅱ、90%≤q＜95%＝Ⅲ、q＜90%＝Ⅳ；
 * 3.合格性判定（BR-02b）：C45/C50/C60 设计等级 + 不同推定强度组合（低于标准值告警）；
 * 4.锈蚀程度分级（BR-03）：≤5%＝Ⅰ、5%~15%＝Ⅱ、15%~30%＝Ⅲ、＞30%＝Ⅳ，含“无锈蚀”非数值文本；
 * 5.设计强度缺失（FR-06）：q 与强度分级显示“待补充”，综合等级“待确认”；
 * 6.电杆信息（FR-05）：预应力/普通杆型、荷载等级≥M 级等参数写入构件备注与锈蚀试验参数。
 * 重复点击时先清理上一批模拟数据再重新生成。
 */
// private void generateMockAssessmentData() {
//     try {
//         List<ProjectBean> projectBeanList = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().loadAll();
//         List<Long> mockProjectIds = new ArrayList<>();
//         if (projectBeanList != null) {
//             for (ProjectBean bean : projectBeanList) {
//                 if (bean != null && bean.id != null && TextUtils.equals(bean.name, MOCK_PROJECT_NAME)) {
//                     mockProjectIds.add(bean.id);
//                 }
//             }
//         }
//         if (!mockProjectIds.isEmpty()) {
//             deleteProjectsForever(mockProjectIds);
//         }
//         ProjectBean project = new ProjectBean();
//         project.name = MOCK_PROJECT_NAME;
//         project.address = "模拟数据";
//         project.id = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().insert(project);
//         String time = StringUtils.getTime();

//         //region 原有5个构件（保留原有业务特殊场景）
//         //构件1：全 Ⅰ 级优秀杆 + Ⅱ 级 a 级开裂边界（0.2mm 归Ⅱ级），配电线路·普通杆·荷载＜M 级
//         ZoneBean zone1 = buildMockZone(project, time, "01",
//                 "配电线路·普通钢筋混凝土杆·荷载等级I级(＜M级)·设计C45·依据SZ-2026-001",
//                 new double[]{0d, 0.20}, new String[]{"无裂缝(未检出)·横向·长0mm", "0.20mm边界·纵向裂缝·长350mm(长度超限待确认Q-06)"},
//                 new double[]{48.0, 45.5}, "C45",
//                 new String[]{"0", "3"}, new String[]{"0.5", "1.0"});
//         //构件2：Ⅱ 级组合（q=96% + 锈蚀12% 轻度），预应力杆·荷载≥M 级（标准≥C60，推定52 低于标准值→告警）
//         ZoneBean zone2 = buildMockZone(project, time, "02",
//                 "输电线路·预应力杆·荷载等级M级(≥M)·设计C50·q=96%·标准值C60：推定52.0低于C60→不符合安全标准告警",
//                 new double[]{0.15}, new String[]{"0.15mm·横向·长120mm"},
//                 new double[]{48.0}, "C50",
//                 new String[]{"12"}, new String[]{"2.0"});
//         //构件3：Ⅲ 级组合（0.3mm 边界 b 级开裂 + q=92% + 锈蚀25% 中度），部分预应力杆·荷载≥M 级
//         ZoneBean zone3 = buildMockZone(project, time, "03",
//                 "输电线路·部分预应力杆·荷载等级M级(≥M)·设计C50·q=92%·标准值C60：推定46.0低于C60→告警",
//                 new double[]{0.30}, new String[]{"0.30mm边界·纵向裂缝·长600mm(长度超限待确认Q-06)"},
//                 new double[]{46.0}, "C50",
//                 new String[]{"25"}, new String[]{"3.5"});
//         //构件4：Ⅳ 级严重组合（0.35mm c 级开裂 + q=84% + 锈蚀35% 重度），预应力杆·荷载≥M 级
//         ZoneBean zone4 = buildMockZone(project, time, "04",
//                 "输电线路·预应力杆·荷载等级M级(≥M)·设计C50·q=84%·标准值C60：推定42.0低于C60→告警",
//                 new double[]{0.35}, new String[]{"0.35mm·纵向裂缝·长800mm(长度超限待确认Q-06)"},
//                 new double[]{42.0}, "C50",
//                 new String[]{"35"}, new String[]{"5.0"});
//         //构件5：设计强度未登记（FR-06 缺失处理）：q 与强度分级“待补充”，综合等级“待确认”；含 Ⅲ/Ⅳ 级锈蚀对照点
//         ZoneBean zone5 = buildMockZone(project, time, "05",
//                 "配电线路·普通钢筋混凝土杆·荷载等级I级(＜M级)·设计强度未登记→q待补充·综合等级待确认",
//                 new double[]{0.25, 0.10}, new String[]{"0.25mm·横向·长200mm", "0.10mm·横向·长80mm"},
//                 new double[]{47.0, 44.0}, "",
//                 new String[]{"18", "32"}, new String[]{"2.5", "4.0"});
//         //endregion

//         //region 【新增全覆盖等级对照构件：3项指标同等级，专门用来测试分级引擎】
//         //构件6：BR01=Ⅰ(0，无裂缝)、BR02a=Ⅰ(q=100%)、BR03=Ⅰ(锈蚀5%)，C50，普通杆
//         ZoneBean zone6 = buildMockZone(project, time, "06",
//                 "配电线路·普通钢筋混凝土杆·荷载等级I级(＜M级)·C50【全Ⅰ级对照】裂缝Ⅰ｜强度比Ⅰ｜锈蚀Ⅰ",
//                 new double[]{0.0}, new String[]{"无裂缝(未检出)·横向·长0mm"},
//                 new double[]{50.0}, "C50",
//                 new String[]{"5"}, new String[]{"0.8"});

//         //构件7：BR01=Ⅱ(0.2mm边界)、BR02a=Ⅱ(q=95%)、BR03=Ⅱ(锈蚀15%)，C50，普通杆
//         ZoneBean zone7 = buildMockZone(project, time, "07",
//                 "配电线路·普通钢筋混凝土杆·荷载等级I级(＜M级)·C50【全Ⅱ级对照】裂缝Ⅱ｜强度比Ⅱ｜锈蚀Ⅱ",
//                 new double[]{0.20}, new String[]{"0.20mm边界·横向·长180mm"},
//                 new double[]{47.5}, "C50",
//                 new String[]{"15"}, new String[]{"1.6"});

//         //构件8：BR01=Ⅲ(0.3mm边界)、BR02a=Ⅲ(q=90%)、BR03=Ⅲ(锈蚀30%)，C50，部分预应力杆
//         ZoneBean zone8 = buildMockZone(project, time, "08",
//                 "输电线路·部分预应力杆·荷载等级M级(≥M)·C50【全Ⅲ级对照】裂缝Ⅲ｜强度比Ⅲ｜锈蚀Ⅲ",
//                 new double[]{0.30}, new String[]{"0.30mm边界·纵向·长450mm"},
//                 new double[]{45.0}, "C50",
//                 new String[]{"30"}, new String[]{"3.2"});

//         //构件9：BR01=Ⅳ(0.31mm>0.3)、BR02a=Ⅳ(q=89%)、BR03=Ⅳ(锈蚀31%)，C50，预应力杆
//         ZoneBean zone9 = buildMockZone(project, time, "09",
//                 "输电线路·预应力杆·荷载等级M级(≥M)·C50【全Ⅳ级对照】裂缝Ⅳ｜强度比Ⅳ｜锈蚀Ⅳ",
//                 new double[]{0.31}, new String[]{"0.31mm·纵向·长700mm"},
//                 new double[]{44.5}, "C50",
//                 new String[]{"31"}, new String[]{"4.8"});
//         //endregion

//         List<ZoneBean> zoneList = Arrays.asList(zone1, zone2, zone3, zone4, zone5, zone6, zone7, zone8, zone9);
//         GreenDaoHelper.getDaoSession(this).getZoneBeanDao().insertInTx(zoneList);
//         //工程级设计强度留空（禁止默认基准值），评估时以各构件 rebounderZoneBean.concreteStrengthDesign 为准
//         AssessmentEngine.setDesignStrength(project.id, "");
//         treatZoneIdSet.clear();
//         queryPageListProject();
//         queryShowZoneList();
//         ToastUtils.showShort("模拟数据已生成：1个工程 / " + zoneList.size() + "个构件");
//     } catch (Exception e) {
//         Logger.e("生成评估模拟数据失败", e);
//         ToastUtils.showShort("模拟数据生成失败"+e);
//     }
// }


/**
 * 构造一套覆盖评估测试场景的模拟数据并入库，用于综合评估展示：
 * 真值表：强度、裂缝、锈蚀 4×4×4=64组全组合，综合分级严格按给定矩阵判定
 * 1.裂缝宽度分级（BR-01）：未检出＝Ⅰ、0.2mm 边界＝Ⅱ、0.3mm 边界＝Ⅲ、＞0.3mm＝Ⅳ
 * 2.强度比 q 分级（BR-02a）：q≥100%＝Ⅰ、95%≤q＜100%＝Ⅱ、90%≤q＜95%＝Ⅲ、q＜90%＝Ⅳ
 * 3.锈蚀程度分级（BR-03）：≤5%＝Ⅰ、5%~15%＝Ⅱ、15%~30%＝Ⅲ、＞30%＝Ⅳ
 * 4.合格性判定（BR-02b）、FR-06设计强度缺失、FR-05杆型信息如需可再追加独立构件
 * 重复点击时先清理上一批模拟数据再重新生成。
 */
private void generateMockAssessmentData() {
    try {
        List<ProjectBean> projectBeanList = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().loadAll();
        List<Long> mockProjectIds = new ArrayList<>();
        if (projectBeanList != null) {
            for (ProjectBean bean : projectBeanList) {
                if (bean != null && bean.id != null && TextUtils.equals(bean.name, MOCK_PROJECT_NAME)) {
                    mockProjectIds.add(bean.id);
                }
            }
        }
        if (!mockProjectIds.isEmpty()) {
            deleteProjectsForever(mockProjectIds);
        }
        ProjectBean project = new ProjectBean();
        project.name = MOCK_PROJECT_NAME;
        project.address = "综合分级真值表4×4×4全组合模拟库";
        project.id = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().insert(project);
        String time = StringUtils.getTime();

        List<ZoneBean> zoneList = new ArrayList<>();

        // 单项基准值
        // 强度：Ⅰ q=100%(50.0)，Ⅱ q=95%(47.5)，Ⅲ q=90%(45.0)，Ⅳ q=89%(44.5)
        double[] strengthVal = {50.0, 47.5, 45.0, 44.5};
        String[] strengthTag = {"Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ"};
        // 裂缝：Ⅰ 0.0，Ⅱ 0.20，Ⅲ 0.30，Ⅳ 0.31
        double[] crackVal = {0.0, 0.20, 0.30, 0.31};
        String[] crackTag = {"Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ"};
        String[] crackDesc = {
                "无裂缝(未检出)·横向·长0mm",
                "0.20mm边界·横向·长180mm",
                "0.30mm边界·纵向·长450mm",
                "0.31mm·纵向·长700mm"
        };
        // 锈蚀：Ⅰ 5%，Ⅱ15%，Ⅲ30%，Ⅳ31%
        String[] rustVal = {"5", "15", "30", "31"};
        String[] rustTag = {"Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ"};
        double[] rustThickness = {0.8, 1.6, 3.2, 4.8};

        // ========== 真值表 [强度][裂缝][锈蚀] → 综合等级 ==========
        char[][] resultTable = {
                // 强度Ⅰ
                {'Ⅰ','Ⅱ','Ⅲ','Ⅳ',
                 'Ⅱ','Ⅱ','Ⅳ','Ⅳ',
                 'Ⅲ','Ⅲ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ'},
                // 强度Ⅱ
                {'Ⅱ','Ⅱ','Ⅲ','Ⅳ',
                 'Ⅱ','Ⅲ','Ⅳ','Ⅳ',
                 'Ⅲ','Ⅲ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ'},
                // 强度Ⅲ
                {'Ⅲ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ'},
                // 强度Ⅳ
                {'Ⅳ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ',
                 'Ⅳ','Ⅳ','Ⅳ','Ⅳ'}
        };

        int zoneNo = 1;
        // 三层循环：强度i(0~3)，裂缝j(0~3)，锈蚀k(0~3)
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                for (int k = 0; k < 4; k++) {
                    int idx = j * 4 + k;
                    char compGrade = resultTable[i][idx];
                    String note = String.format("【强度%s｜裂缝%s｜锈蚀%s → 综合%s】C50基准",
                            strengthTag[i], crackTag[j], rustTag[k], compGrade);

                    String zoneCode = String.format("%02d", zoneNo);
                    ZoneBean zone = buildMockZone(project, time, zoneCode,
                            note,
                            new double[]{crackVal[j]},
                            new String[]{crackDesc[j]},
                            new double[]{strengthVal[i]},
                            "C50",
                            new String[]{rustVal[k]},
                            new String[]{String.valueOf(rustThickness[k])});
                    zoneList.add(zone);
                    zoneNo++;
                }
            }
        }

        GreenDaoHelper.getDaoSession(this).getZoneBeanDao().insertInTx(zoneList);
        AssessmentEngine.setDesignStrength(project.id, "");
        treatZoneIdSet.clear();
        queryPageListProject();
        queryShowZoneList();
        ToastUtils.showShort("模拟数据已生成：1个工程 / " + zoneList.size() + "个构件（4×4×4真值矩阵）");
    } catch (Exception e) {
        Logger.e("生成评估模拟数据失败", e);
        ToastUtils.showShort("模拟数据生成失败"+e);
    }
}



    /**
     * 按测点数组构造一个模拟构件：缝宽（含走向/长度备注）、回弹强度（含设计强度等级）、锈蚀（含距根距离）
     */
    private ZoneBean buildMockZone(ProjectBean project, String time, String number, String remark,
                                   double[] widths, String[] widthRemarks,
                                   double[] strengths, String designStrength,
                                   String[] corrosionRates, String[] distances) {
        ZoneBean zone = new ZoneBean();
        zone.projectId = project.id;
        zone.projectName = project.name;
        zone.number = number;
        zone.remark = remark;
        //缝宽数据：width=0 表示未检出；widthAngle 90＝纵向裂缝、0＝横向裂缝
        List<WidthBean> widthBeanList = new ArrayList<>();
        for (int i = 0; i < widths.length; i++) {
            WidthBean widthBean = new WidthBean();
            widthBean.id = i + 1;
            widthBean.time = time;
            widthBean.width = widths[i];
            widthBean.widthRaw = widths[i];
            widthBean.widthAngle = widthRemarks[i].contains("纵向") ? 90f : 0f;
            widthBeanList.add(widthBean);
        }
        zone.f230ZoneBean = new F230ZoneBean();
        zone.f230ZoneBean.strZoneList = new Gson().toJson(widthBeanList);
        zone.f230ZoneBean.zoneCount = widthBeanList.size();
        zone.f230ZoneBean.startTime = time;
        //回弹数据：直接给定推定强度值，设计强度等级写入 concreteStrengthDesign（如 C45），空＝未登记
        //RebounderBean 无无参构造（有参构造会触发回弹换算），改用 Gson 反序列化直接填充字段
        List<RebounderBean> rebounderBeanList = new ArrayList<>();
        for (double strength : strengths) {
            String strengthText = AssessmentEngine.fmt(strength);
            String json = "{\"average\":" + strength + ",\"carbonize\":" + strength + ",\"strCar\":\"" + strengthText + "\","
                    + "\"pouringSurface\":0,\"surface\":3,\"angle\":1,\"standardId\":1,"
                    + "\"testNumber\":[],\"outliersNumber\":[]}";
            rebounderBeanList.add(new Gson().fromJson(json, RebounderBean.class));
        }
        zone.rebounderZoneBean = new RebounderZoneBean();
        zone.rebounderZoneBean.concreteStrengthDesign = TextUtils.isEmpty(designStrength) ? "" : designStrength;
        zone.rebounderZoneBean.detectionStandard = 1;
        zone.rebounderZoneBean.detectionSurface = 3;
        zone.rebounderZoneBean.detectionAngle = 1;
        zone.rebounderZoneBean.min = strengths[0];
        zone.rebounderZoneBean.average = strengths[0];
        zone.rebounderZoneBean.stdDev = 0d;
        zone.rebounderZoneBean.presumption = strengths[0];
        zone.rebounderZoneBean.strMin = AssessmentEngine.fmt(strengths[0]);
        zone.rebounderZoneBean.strAverage = AssessmentEngine.fmt(strengths[0]);
        zone.rebounderZoneBean.strStdDev = "0";
        zone.rebounderZoneBean.strPresumption = AssessmentEngine.fmt(strengths[0]);
        zone.rebounderZoneBean.strZoneList = new Gson().toJson(rebounderBeanList);
        zone.rebounderZoneBean.zoneCount = rebounderBeanList.size();
        zone.rebounderZoneBean.startTime = time;
        //锈蚀数据：corrosion1 支持数值文本与“无锈蚀”等非数值文本（解析按0处理）
        List<CorrosionBean> corrosionBeanList = new ArrayList<>();
        for (int i = 0; i < corrosionRates.length; i++) {
            corrosionBeanList.add(new CorrosionBean(distances[i], "14", "14", corrosionRates[i]));
        }
        zone.corrosionZoneBean = new CorrosionZoneBean();
        //杆型/荷载等级信息：0＝普通锥形杆，规范0＝GB/T 4623-2025
        zone.corrosionZoneBean.poleType = remark.contains("普通") ? 0 : 1;
        zone.corrosionZoneBean.poleStandard = 0;
        zone.corrosionZoneBean.poleHeight = "12";
        zone.corrosionZoneBean.poleHeightReinforce = "12";
        zone.corrosionZoneBean.poleBottomDiameter = "310";
        zone.corrosionZoneBean.poleTopDiameter = "190";
        zone.corrosionZoneBean.rebarDiameter = "14";
        zone.corrosionZoneBean.hoopingDiameter = 4;
        zone.corrosionZoneBean.Distance = distances[0];
        zone.corrosionZoneBean.strZoneList = new Gson().toJson(corrosionBeanList);
        zone.corrosionZoneBean.zoneCount = corrosionBeanList.size();
        zone.corrosionZoneBean.startTime = time;
        return zone;
    }

    //---------------------打开--------------------------
    private void openZoneDetails() {
        if (projectBean == null || projectBean.id == null) {
            ToastUtils.showShort("请选择一个工程");
            return;
        }
        if (zoneBean == null || zoneBean.id == null) {
            ToastUtils.showShort("请选择一个构件");
            return;
        }
        //以数据库最新数据为准，避免使用已删除/过期的对象导致详情页空指针
        ZoneBean latestZone = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().load(zoneBean.id);
        if (latestZone == null) {
            ToastUtils.showShort("该构件数据不存在，请重新选择");
            zoneBean = null;
            refreshTextView(false);
            return;
        }
        ProjectBean latestProject = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().load(latestZone.projectId);
        if (latestProject == null) {
            ToastUtils.showShort("该构件所属工程不存在，请重新选择");
            projectBean = null;
            zoneBean = null;
            queryPageListProject();
            return;
        }
        projectBean = latestProject;
        zoneBean = latestZone;
        try {
            Intent intent = new Intent(this, DataDetailsActivity.class);
            //只传主键，详情页自行查库，避免 Serializable 过大触发 TransactionTooLargeException
            intent.putExtra(DataDetailsActivity.EXTRA_PROJECT_ID, latestProject.id.longValue());
            intent.putExtra(DataDetailsActivity.EXTRA_ZONE_ID, latestZone.id.longValue());
            startActivity(intent);
        } catch (Exception e) {
            Logger.e("打开检测数据失败", e);
            ToastUtils.showShort("打开失败，请重试");
        }
    }

    //---------------------导出--------------------------
    private void exportData() {
        if (treatZoneIdSet.isEmpty()) {
            ToastUtils.showShort("暂无可导出的数据");
            return;
        }
        //U盘校验失败必须中断流程，否则会在无U盘时继续进入导出页
        if (StaticConstant.usbHelper == null || StaticConstant.usbHelper.rootFolder == null) {
            ToastUtils.showShort("未识别到U盘");
            return;
        }
        //剔除数据库中已不存在的构件，避免导出页 unique() 取到 null 后崩溃
        Set<Long> validIdSet = new HashSet<>();
        for (Long id : treatZoneIdSet) {
            if (id == null) {
                continue;
            }
            if (GreenDaoHelper.getDaoSession(this).getZoneBeanDao().load(id) != null) {
                validIdSet.add(id);
            }
        }
        treatZoneIdSet.retainAll(validIdSet);
        if (treatZoneIdSet.isEmpty()) {
            ToastUtils.showShort("暂无可导出的数据");
            queryShowZoneList();
            return;
        }
        showExportDialog();
    }

    private void showExportDialog() {
        StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        styleAlertDialog.setContent("确定导出数据？")
                .setLeftButton("取消", v -> styleAlertDialog.dismiss())
                .setRightButton("确定", v -> {
                    styleAlertDialog.dismiss();
                    startExportActivity();
                });
        showDialogSafely(styleAlertDialog);
    }

    private void startExportActivity() {
        //点击“确定”时U盘可能已被拔出，需再次校验
        if (StaticConstant.usbHelper == null || StaticConstant.usbHelper.rootFolder == null) {
            ToastUtils.showShort("未识别到U盘");
            return;
        }
        if (treatZoneIdSet.isEmpty()) {
            ToastUtils.showShort("暂无可导出的数据");
            return;
        }
        try {
            Intent intent;
            if (TextUtils.equals(StaticConstant.APP_TYPE_DEFAULT, StaticConstant.APP_CORROSION)) {
                intent = new Intent(this, DataExportDataActivity.class);
            } else {
                intent = new Intent(this, DataExportThicknessActivity.class);
            }
            intent.putExtra("treatZoneIdSet", new Gson().toJson(treatZoneIdSet));
            startActivity(intent);
        } catch (Exception e) {
            Logger.e("跳转数据导出页失败", e);
            ToastUtils.showShort("导出失败，请重试");
        }
    }

    //---------------------删除（移入回收站）--------------------------
    private void deleteCheckedItems() {
        Set<Long> checkedProjectIds = new HashSet<>();
        for (ProjectBean bean : projectListAdapter.getItems()) {
            if (bean != null && bean.id != null && bean.isSelected_treat) {
                checkedProjectIds.add(bean.id);
            }
        }
        if (checkedProjectIds.isEmpty() && treatZoneIdSet.isEmpty()) {
            ToastUtils.showShort("请勾选删除项");
            return;
        }
        StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        styleAlertDialog.setContent("确定删除勾选项？\n删除后移入回收站，可在回收站中恢复。")
                .setLeftButton("取消", v -> styleAlertDialog.dismiss())
                .setRightButton("确定", v -> {
                    styleAlertDialog.dismiss();
                    moveToRecycleBin(checkedProjectIds);
                });
        showDialogSafely(styleAlertDialog);
    }

    private void moveToRecycleBin(Set<Long> checkedProjectIds) {
        RecycleBinUtils.addProjects(checkedProjectIds);
        RecycleBinUtils.addZones(treatZoneIdSet);
        treatZoneIdSet.clear();
        queryPageListProject();
        queryShowZoneList();
        ToastUtils.showShort("已移入回收站");
    }

    //---------------------回收站--------------------------
    private void showRecycleBinWindow() {
        List<RecycleItem> items = loadRecycleItems();
        if (items.isEmpty()) {
            ToastUtils.showShort("回收站为空");
            return;
        }
        dismissRecycleBinWindow();
        List<String> labelList = new ArrayList<>();
        for (RecycleItem item : items) {
            labelList.add(item.label);
        }
        try {
            recycleBinWindow = new ListPopupWindow(this);
            recycleBinWindow.setAnchorView(binding.btnRecycle);
            recycleBinWindow.setAdapter(new ArrayAdapter<>(this, R.layout.sp_item_dropdown, labelList));
            recycleBinWindow.setBackgroundDrawable(ContextCompat.getDrawable(this, R.drawable.bg_white));
            recycleBinWindow.setContentWidth(SizeUtils.dp2px(360));
            recycleBinWindow.setModal(true);
            recycleBinWindow.setOnItemClickListener((parent, view, position, itemId) -> {
                dismissRecycleBinWindow();
                if (position < 0 || position >= items.size()) {
                    return;
                }
                showRecycleItemDialog(items.get(position));
            });
            recycleBinWindow.show();
        } catch (Exception e) {
            Logger.e("回收站下拉框显示失败", e);
            recycleBinWindow = null;
            ToastUtils.showShort("回收站打开失败");
        }
    }

    private void dismissRecycleBinWindow() {
        if (recycleBinWindow != null) {
            try {
                if (recycleBinWindow.isShowing()) {
                    recycleBinWindow.dismiss();
                }
            } catch (Exception e) {
                Logger.e("回收站下拉框关闭失败", e);
            }
            recycleBinWindow = null;
        }
    }

    /**
     * 读取回收站内容，同时清理数据库中已不存在的无效记录
     */
    private List<RecycleItem> loadRecycleItems() {
        List<RecycleItem> items = new ArrayList<>();
        //工程
        Set<Long> recycledProjectIds = RecycleBinUtils.getRecycledProjectIds();
        Set<Long> validProjectIds = new HashSet<>();
        for (Long id : recycledProjectIds) {
            ProjectBean bean = GreenDaoHelper.getDaoSession(this).getProjectBeanDao().load(id);
            if (bean == null) {
                continue;
            }
            validProjectIds.add(id);
            items.add(new RecycleItem(true, id, "【工程】" + safeText(bean.name)));
        }
        //构件
        Set<Long> recycledZoneIds = RecycleBinUtils.getRecycledZoneIds();
        Set<Long> validZoneIds = new HashSet<>();
        for (Long id : recycledZoneIds) {
            ZoneBean bean = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().load(id);
            if (bean == null) {
                continue;
            }
            validZoneIds.add(id);
            //所属工程已在回收站时，构件随工程一起恢复，不单独展示
            if (validProjectIds.contains(bean.projectId) || RecycleBinUtils.isProjectRecycled(bean.projectId)) {
                continue;
            }
            items.add(new RecycleItem(false, id, "【构件】" + safeText(bean.projectName) + " / " + safeText(bean.number)));
        }
        if (validProjectIds.size() != recycledProjectIds.size()) {
            RecycleBinUtils.retainProjects(validProjectIds);
        }
        if (validZoneIds.size() != recycledZoneIds.size()) {
            RecycleBinUtils.retainZones(validZoneIds);
        }
        return items;
    }

    private void showRecycleItemDialog(RecycleItem item) {
        if (item == null || item.id == null) {
            return;
        }
        StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        styleAlertDialog.setContent(item.label + "\n\n恢复：重新显示在列表中\n删除：彻底删除，不可恢复")
                .setLeftButton("恢复", v -> {
                    styleAlertDialog.dismiss();
                    restoreRecycleItem(item);
                })
                .setRightButton("删除", v -> {
                    styleAlertDialog.dismiss();
                    confirmDeleteForever(item);
                });
        showDialogSafely(styleAlertDialog);
    }

    private void confirmDeleteForever(RecycleItem item) {
        StyleAlertDialog styleAlertDialog = new StyleAlertDialog(this);
        styleAlertDialog.setContent("确定彻底删除 " + item.label + " ？\n该操作不可恢复！")
                .setLeftButton("取消", v -> styleAlertDialog.dismiss())
                .setRightButton("确定", v -> {
                    styleAlertDialog.dismiss();
                    deleteForever(item);
                });
        showDialogSafely(styleAlertDialog);
    }

    private void restoreRecycleItem(RecycleItem item) {
        if (item.isProject) {
            RecycleBinUtils.removeProjects(Collections.singletonList(item.id));
            //恢复工程时，其下构件一并恢复
            Set<Long> zoneIds = new HashSet<>();
            List<ZoneBean> zoneBeanList = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().queryBuilder()
                    .where(ZoneBeanDao.Properties.ProjectId.eq(item.id)).list();
            if (zoneBeanList != null) {
                for (ZoneBean bean : zoneBeanList) {
                    if (bean != null && bean.id != null) {
                        zoneIds.add(bean.id);
                    }
                }
            }
            RecycleBinUtils.removeZones(zoneIds);
        } else {
            RecycleBinUtils.removeZones(Collections.singletonList(item.id));
        }
        queryPageListProject();
        queryShowZoneList();
        ToastUtils.showShort("已恢复");
    }

    private void deleteForever(RecycleItem item) {
        if (item.isProject) {
            deleteProjectsForever(Collections.singletonList(item.id));
        } else {
            deleteZonesForever(Collections.singletonList(item.id));
        }
        queryPageListProject();
        queryShowZoneList();
        if (projectListAdapter.getItems().isEmpty()) {
            SPUtils.getInstance().put("last-config-ZoneBean", "");
        }
        ToastUtils.showShort("已彻底删除");
    }

    /**
     * 彻底删除构件：清理图片缓存 + 数据库删除 + 回收站记录清理
     */
    private void deleteZonesForever(Collection<Long> zoneIds) {
        Set<Long> ids = new HashSet<>();
        if (zoneIds != null) {
            for (Long id : zoneIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        for (Long id : ids) {
            deleteZoneImageCache(GreenDaoHelper.getDaoSession(this).getZoneBeanDao().load(id));
        }
        GreenDaoHelper.getDaoSession(this).getZoneBeanDao().deleteByKeyInTx(ids);
        RecycleBinUtils.removeZones(ids);
        treatZoneIdSet.removeAll(ids);
        if (zoneBean != null && ids.contains(zoneBean.id)) {
            zoneBean = null;
            refreshTextView(false);
        }
    }

    /**
     * 彻底删除工程：级联删除其下所有构件
     */
    private void deleteProjectsForever(Collection<Long> projectIds) {
        Set<Long> ids = new HashSet<>();
        if (projectIds != null) {
            for (Long id : projectIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        Set<Long> zoneIds = new HashSet<>();
        for (Long projectId : ids) {
            List<ZoneBean> zoneBeanList = GreenDaoHelper.getDaoSession(this).getZoneBeanDao().queryBuilder()
                    .where(ZoneBeanDao.Properties.ProjectId.eq(projectId)).list();
            if (zoneBeanList != null) {
                for (ZoneBean bean : zoneBeanList) {
                    if (bean != null && bean.id != null) {
                        zoneIds.add(bean.id);
                    }
                }
            }
            GreenDaoHelper.getDaoSession(this).getProjectBeanDao().deleteByKey(projectId);
        }
        deleteZonesForever(zoneIds);
        RecycleBinUtils.removeProjects(ids);
        if (projectBean != null && ids.contains(projectBean.id)) {
            projectBean = null;
            zoneBean = null;
            refreshTextView(false);
        }
    }

    private void deleteZoneImageCache(ZoneBean bean) {
        if (bean == null || TextUtils.isEmpty(bean.number)) {
            return;
        }
        if (bean.f230ZoneBean == null || bean.f230ZoneBean.zoneCount <= 0) {
            return;
        }
        String strDir = StaticConstant.dataFilePathCache + "image_native/" + bean.number + "/";
        try {
            File fileDir = new File(strDir);
            if (fileDir.exists()) {
                DeleteFileUtils.deleteDirectory(strDir);
            }
        } catch (Exception e) {
            Logger.e("删除图片缓存失败：" + strDir, e);
        }
    }

    //---------------------对话框--------------------------
    private void showDialogSafely(StyleAlertDialog dialog) {
        if (dialog == null || isFinishing() || isDestroyed()) {
            return;
        }
        dismissCurrentDialog();
        try {
            dialog.show();
            currentDialog = dialog;
        } catch (Exception e) {
            Logger.e("对话框显示失败", e);
            currentDialog = null;
        }
    }

    private void dismissCurrentDialog() {
        if (currentDialog != null) {
            try {
                if (currentDialog.isShowing()) {
                    currentDialog.dismiss();
                }
            } catch (Exception e) {
                Logger.e("对话框关闭失败", e);
            }
            currentDialog = null;
        }
    }

    /**
     * 回收站条目
     */
    private static class RecycleItem {
        private final boolean isProject;
        private final Long id;
        private final String label;

        private RecycleItem(boolean isProject, Long id, String label) {
            this.isProject = isProject;
            this.id = id;
            this.label = label;
        }
    }

    //---------------------USB--------------------------
    private void initUsbHelper() {
        //U盘只能识别Pad格式化的U盘或格式化选FAT32的文件系统
        StaticConstant.usbHelper = new UsbHelper(this, new USBBroadCastReceiver.UsbListener() {
            @Override
            public void insertUsb(UsbDevice device_add) {
                ToastUtils.showShort("U盘插入");
                initCurrentFolder();
            }

            @Override
            public void removeUsb(UsbDevice device_remove) {
                ToastUtils.showShort("U盘被拔出");
                if (StaticConstant.usbHelper != null) {
                    StaticConstant.usbHelper.rootFolder = null;
                }
            }

            @Override
            public void getReadUsbPermission(UsbDevice usbDevice) {
                initCurrentFolder();
            }

            @Override
            public void failedReadUsb(UsbDevice usbDevice) {
            }
        });
        initCurrentFolder();
    }

    private final CompositeDisposable mRxEvent = new CompositeDisposable();

    private void initCurrentFolder() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Observable<Integer> observableIdentificationUsb = Observable.create(e -> {
            UsbHelper usbHelper = StaticConstant.usbHelper;
            if (usbHelper == null) {
                e.onComplete();
                return;
            }
            //getDeviceList() 在 context/usbManager 异常时会返回 null，必须判空
            UsbMassStorageDevice[] usbMassStorageDevices = usbHelper.getDeviceList();
            if (usbMassStorageDevices != null && usbMassStorageDevices.length > 0) {
                if (usbHelper.rootFolder == null) {
                    usbHelper.readDevice(usbMassStorageDevices[0]);
                }
                if (usbHelper.rootFolder != null) {
                    ToastUtils.showShort("U盘识别成功");
                }
            }
            e.onComplete();
        });
        Disposable disposable = observableIdentificationUsb.subscribeOn(Schedulers.io())
                .subscribe(integer -> {
                }, throwable -> Logger.e("U盘识别异常", throwable));
        mRxEvent.add(disposable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        dismissRecycleBinWindow();
        dismissCurrentDialog();
        mRxEvent.clear();
        if (StaticConstant.usbHelper != null) {
            StaticConstant.usbHelper.finishUsbHelper();
        }
    }
}