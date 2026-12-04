package com.lx04.livetv;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 系统定时更新任务，实际工作在后台线程完成。 */
public class UpdateJobService extends JobService {

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Updater.update(getApplicationContext());
                } catch (Throwable ignored) {
                    // 更新失败不影响 App 正常播放缓存内容
                }
                jobFinished(params, false);
            }
        }, "lx04-update").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
