package com.zhenan.abroller;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.util.Log;

/**
 * 健腹轮计次检测器 v2。
 *
 * 用加速度（去重力后的线性加速度）+ 陀螺仪两路信号：
 *  - 对每路信号，用最近 2.5 秒数据的主方向（协方差主特征向量）做"推拉轴"，
 *    把三维信号投影到轴上得到一维来回摆动的信号 s；
 *  - 用带迟滞的过零状态机数周期：s 冲过 +T 记一次"出去"，再落到 -T 记一次"回来"，
 *    每凑齐一次完整来回（+ → - → +）计 1 次；半周期至少 0.45 秒，防止抖动手抖误计；
 *  - 计次用加速度信号（实测更稳），陀螺仪信号同步记录用于校准。
 */
public class RepDetector implements SensorEventListener {

    private static final String TAG = "AbRoller";

    public interface Listener {
        void onRep(int count);
    }

    /** 灵敏度：低 / 中 / 高 → 加速度阈值 (m/s^2)，越小越灵敏。 */
    public static final float[] THRESHOLDS = {0.26f, 0.18f, 0.13f};

    private static final int RING = 128;              // ~2.5s @50Hz
    private static final long MIN_HALF_MS = 800;      // 半周期最短时间（真实推/收半程约 1.2~1.6 秒）
    private static final int PCA_EVERY = 5;           // ~10Hz 更新一次主轴
    private static final double A_SIG = 0.10;         // 对投影信号再做一级低通（≈0.2 秒时间常数），滤掉抖动尖峰
    private static final long SETTLE_MS = 1500;       // 开始后的静置期：点按启动时手表的晃动不计入

    private boolean running = false;
    private int count = 0;
    private float threshold = THRESHOLDS[1];
    private final Listener listener;

    // 加速度信号
    private boolean hasGravity = false;
    private final double[] g = new double[3];
    private final double[] linSm = new double[3];
    private final AxisTracker accTracker = new AxisTracker();
    private int tick = 0;
    private long lastAccTs = 0;
    private double sAcc = 0;
    private double sFilt = 0;
    private int state = 0;            // 0=未知, +1=刚冲过 +T, -1=刚落到 -T
    private int half = 0;             // 已完成的半周期数
    private long lastSwitchTs = 0;
    private long lastCountTs = 0;
    private long startTs = 0;

    // 陀螺仪信号（记录用 + 备用）
    private final double[] gyrSm = new double[3];
    private boolean hasGyro = false;
    private final AxisTracker gyrTracker = new AxisTracker();
    private volatile double sGyro = 0;

    public RepDetector(Listener listener) {
        this.listener = listener;
    }

    public void setLevel(int level) {
        if (level < 0) level = 0;
        if (level > 2) level = 2;
        threshold = THRESHOLDS[level];
        Log.d(TAG, "sensitivity level=" + level + " threshold=" + threshold);
    }

    public float getThreshold() { return threshold; }
    public double getLastSignal() { return sAcc; }
    public double getAxisX() { return accTracker.axis[0]; }
    public double getAxisY() { return accTracker.axis[1]; }

    public void start() {
        count = 0;
        state = 0; half = 0;
        lastSwitchTs = 0; lastCountTs = 0;
        startTs = System.currentTimeMillis();
        running = true;
        hasGravity = false; hasGyro = false;
        tick = 0; lastAccTs = 0;
        sAcc = 0; sFilt = 0;
        for (int i = 0; i < 3; i++) { g[i] = 0; linSm[i] = 0; gyrSm[i] = 0; }
        accTracker.reset(); gyrTracker.reset();
        Log.d(TAG, "detector start");
    }

    public void stop() {
        running = false;
        Log.d(TAG, "detector stop, count=" + count + " half=" + half);
    }

    public int getCount() { return count; }

    public void addManual() {
        count++;
        if (listener != null) listener.onRep(count);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (!running) return;
        long ts = System.currentTimeMillis();
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            handleAcc(e.values[0], e.values[1], e.values[2], ts);
        } else if (e.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            handleGyro(e.values[0], e.values[1], e.values[2], ts);
        }
    }

    private void handleAcc(double ax, double ay, double az, long ts) {
        if (lastAccTs != 0 && ts - lastAccTs > 500) {
            // 中断过久，重置信号状态（保留计数）
            hasGravity = false;
            accTracker.reset();
            state = 0; half = 0; sFilt = 0;
        }
        lastAccTs = ts;

        if (!hasGravity) {
            g[0] = ax; g[1] = ay; g[2] = az;
            for (int i = 0; i < 3; i++) linSm[i] = 0;
            hasGravity = true;
            return;
        }
        final double aG = 0.06;
        g[0] += aG * (ax - g[0]);
        g[1] += aG * (ay - g[1]);
        g[2] += aG * (az - g[2]);
        double lx = ax - g[0], ly = ay - g[1], lz = az - g[2];

        final double aL = 0.18;
        linSm[0] += aL * (lx - linSm[0]);
        linSm[1] += aL * (ly - linSm[1]);
        linSm[2] += aL * (lz - linSm[2]);

        accTracker.add(lx, ly, lz);

        tick++;
        if (tick % PCA_EVERY == 0 && accTracker.count > 20) accTracker.updateAxis();

        double[] a = accTracker.axis;
        sAcc = linSm[0] * a[0] + linSm[1] * a[1] + linSm[2] * a[2];
        // 二级低通：只保留"整段推出/整段收回"的慢变分量，高频毛刺不再触发状态切换
        sFilt += A_SIG * (sAcc - sFilt);

        if (tick % 5 == 0) {
            Log.d(TAG, String.format(java.util.Locale.US,
                    "sig acc %+.2f filt %+.2f gyro %+.2f st %d half %d axis %.2f,%.2f,%.2f",
                    sAcc, sFilt, sGyro, state, half, a[0], a[1], a[2]));
        }

        if (ts - startTs < SETTLE_MS) {
            state = 0; half = 0;
            return;
        }
        float T = threshold;
        if (sFilt > T) {
            onSide(+1, ts, sFilt);
        } else if (sFilt < -T) {
            onSide(-1, ts, sFilt);
        }
    }

    /** 带迟滞的半周期状态机：每完成一个来回（两次反向切换）计 1 次。 */
    private void onSide(int side, long ts, double s) {
        if (state == 0) {
            state = side;
            lastSwitchTs = ts;
            return;
        }
        if (side == state) return;
        if (ts - lastSwitchTs < MIN_HALF_MS) return;
        state = side;
        lastSwitchTs = ts;
        half++;
        if (half % 2 == 0 && ts - lastCountTs >= 2 * MIN_HALF_MS) {
            count++;
            lastCountTs = ts;
            Log.d(TAG, String.format(java.util.Locale.US, "REP %d s=%+.2f axis=%.2f,%.2f,%.2f", count, s,
                    accTracker.axis[0], accTracker.axis[1], accTracker.axis[2]));
            if (listener != null) listener.onRep(count);
        }
    }

    private void handleGyro(double wx, double wy, double wz, long ts) {
        if (!hasGyro) {
            for (int i = 0; i < 3; i++) gyrSm[i] = 0;
            hasGyro = true;
        }
        final double aS = 0.35;
        gyrSm[0] += aS * (wx - gyrSm[0]);
        gyrSm[1] += aS * (wy - gyrSm[1]);
        gyrSm[2] += aS * (wz - gyrSm[2]);
        gyrTracker.add(wx, wy, wz);
        if (gyrTracker.count > 20 && tick % PCA_EVERY == 0) gyrTracker.updateAxis();
        double[] a = gyrTracker.axis;
        sGyro = gyrSm[0] * a[0] + gyrSm[1] * a[1] + gyrSm[2] * a[2];
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    /** 环形缓冲 + 协方差主方向（幂迭代），带符号锁定和向量平滑，避免主轴乱跳。 */
    static class AxisTracker {
        final double[][] ring = new double[RING][3];
        int idx = 0, count = 0;
        final double[] axis = {1, 0, 0};
        boolean hasAxis = false;
        double variance = 0;

        void reset() {
            idx = 0; count = 0; hasAxis = false; variance = 0;
            axis[0] = 1; axis[1] = 0; axis[2] = 0;
        }

        void add(double x, double y, double z) {
            ring[idx][0] = x; ring[idx][1] = y; ring[idx][2] = z;
            idx = (idx + 1) % RING;
            if (count < RING) count++;
        }

        void updateAxis() {
            double mx = 0, my = 0, mz = 0;
            for (int i = 0; i < count; i++) {
                mx += ring[i][0]; my += ring[i][1]; mz += ring[i][2];
            }
            mx /= count; my /= count; mz /= count;
            double cxx = 0, cxy = 0, cxz = 0, cyy = 0, cyz = 0, czz = 0;
            for (int i = 0; i < count; i++) {
                double x = ring[i][0] - mx, y = ring[i][1] - my, z = ring[i][2] - mz;
                cxx += x * x; cxy += x * y; cxz += x * z;
                cyy += y * y; cyz += y * z; czz += z * z;
            }
            double vx = axis[0], vy = axis[1], vz = axis[2];
            for (int it = 0; it < 8; it++) {
                double nx = cxx * vx + cxy * vy + cxz * vz;
                double ny = cxy * vx + cyy * vy + cyz * vz;
                double nz = cxz * vx + cyz * vy + czz * vz;
                double n = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (n < 1e-9) return;
                vx = nx / n; vy = ny / n; vz = nz / n;
            }
            variance = cxx * vx * vx + cyy * vy * vy + czz * vz * vz + 2 * (cxy * vx * vy + cxz * vx * vz + cyz * vy * vz);
            if (!hasAxis) {
                axis[0] = vx; axis[1] = vy; axis[2] = vz;
                hasAxis = true;
                return;
            }
            double dot = vx * axis[0] + vy * axis[1] + vz * axis[2];
            if (dot < 0) { vx = -vx; vy = -vy; vz = -vz; dot = -dot; }
            if (dot < 0.2) return;  // 方向突变，暂不采用
            // 平滑更新（90% 旧 + 10% 新）
            double bx = 0.9 * axis[0] + 0.1 * vx;
            double by = 0.9 * axis[1] + 0.1 * vy;
            double bz = 0.9 * axis[2] + 0.1 * vz;
            double bn = Math.sqrt(bx * bx + by * by + bz * bz);
            if (bn < 1e-9) return;
            axis[0] = bx / bn; axis[1] = by / bn; axis[2] = bz / bn;
        }
    }
}
