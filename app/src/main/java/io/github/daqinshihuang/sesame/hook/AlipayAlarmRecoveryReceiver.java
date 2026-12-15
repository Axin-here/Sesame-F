package io.github.daqinshihuang.sesame.hook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

import io.github.daqinshihuang.sesame.util.KeepAliveHelper;

/**
 * 模块进程中的支付宝闹钟恢复入口。
 * <p>系统闹钟到期时，无论支付宝进程是否存活，都由本静态接收器接住：
 * 先转发执行指令给支付宝主进程（其动态 ACTION_ALARM_EXECUTE 接收器校验 nonce 后执行本轮任务），
 * 再用 KeepAliveHelper 静默拉起支付宝（进程已死时转发落空，靠它兜底，进程启动后自行重排下一轮）。
 */
public final class AlipayAlarmRecoveryReceiver extends BroadcastReceiver {

    private static final String TAG = "Sesame-AlarmRecovery";

    private static final String ALIPAY_PACKAGE = "com.eg.android.AlipayGphone";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String nonce = intent == null ? null : intent.getStringExtra("nonce");
            // 1) 转发执行指令：支付宝进程还活着时，由其动态接收器校验 nonce 并执行本定时点任务
            Intent forward = new Intent(ApplicationHook.ACTION_ALARM_EXECUTE);
            forward.setPackage(ALIPAY_PACKAGE);
            if (nonce != null) {
                forward.putExtra("nonce", nonce);
            }
            try {
                context.sendBroadcast(forward);
            } catch (Throwable ignored) {
            }
            // 2) 拉起支付宝：进程已死时转发落空，静默唤醒主进程兜底
            List<KeepAliveHelper.WakeTarget> targets = new ArrayList<>();
            targets.add(new KeepAliveHelper.WakeTarget(ALIPAY_PACKAGE,
                    "com.alipay.mobile.security.widget.receiver.WidgetJSAddReceiver",
                    "com.alipay.widget.js.add"));
            targets.add(new KeepAliveHelper.WakeTarget(ALIPAY_PACKAGE,
                    "com.alipay.android.msp.core.component.CertPayReceiver",
                    "com.alipay.android.app.pay.certpay"));
            KeepAliveHelper.wake(context, ALIPAY_PACKAGE, targets,
                    message -> android.util.Log.i(TAG, message));
        } catch (Throwable t) {
            // 静态接收器 onReceive 不能抛异常，否则系统会把模块进程标记为崩溃
            android.util.Log.w(TAG, "recover error", t);
        }
    }
}
