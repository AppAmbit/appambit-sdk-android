package com.appambit.sdk;

import static com.appambit.sdk.AppConstants.DID_APP_CRASH;
import static com.appambit.sdk.utils.JsonConvertUtils.toJson;
import android.content.Context;
import androidx.annotation.NonNull;
import com.appambit.sdk.models.logs.ExceptionInfo;
import com.appambit.sdk.utils.AppAmbitLogger;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CrashHandler implements Thread.UncaughtExceptionHandler {

    private static Context context = null;
    private final Thread.UncaughtExceptionHandler defaultHandler;
    private static final String TAG = CrashHandler.class.getSimpleName();

    public CrashHandler(@NonNull Context context) {
        CrashHandler.context = context.getApplicationContext();
        this.defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
    }

    public static void initialize(Context context) {
        CrashHandler crashHandler = new CrashHandler(context);
        Thread.setDefaultUncaughtExceptionHandler(crashHandler);
        AppAmbitLogger.d(TAG, "Crash handler installed successfully");
    }

    @Override
    public void uncaughtException(@NonNull Thread thread, @NonNull Throwable throwable) {
        try {
            ExceptionInfo exceptionInfo = ExceptionInfo.fromThrowable(context, throwable);

            if(!Analytics.isManualSessionEnabled()) {
                SessionManager.saveEndSession();
            }

            if(!SessionManager.isSessionActivate()) {
                return;
            }

            saveCrashToFileJson(context, exceptionInfo);

            createCrashFlag(context);
            AppAmbitLogger.e(TAG, "Crash detected and saved", throwable);

        } catch (Exception e) {
            AppAmbitLogger.e(TAG, "Error saving crash information", e);
        } finally {
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        }
    }

    private static void saveCrashToFileJson(Context context, @NonNull ExceptionInfo info) {
        try {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File crashFile = new File(context.getFilesDir(), "crash_" + timeStamp + ".json");

            String json = toJson(info);
            AppAmbitLogger.d(TAG, "JSON: " + json);
            try (FileWriter writer = new FileWriter(crashFile)) {
                writer.write(json);
            }

            AppAmbitLogger.d(TAG, "Crash JSON saved in: " + crashFile.getAbsolutePath());

        } catch (Exception e) {
            AppAmbitLogger.e(TAG, "Error saving crash information to file", e);
        }
    }

    public static void setCrashFlag(@NonNull Context context, boolean didCrash) {
        File flagFile = new File(context.getFilesDir(), DID_APP_CRASH);
        if (didCrash) {
            if (!flagFile.exists()) {
                createCrashFlag(context);
            }
        } else {
            if (flagFile.exists()) {
                clearCrashFile(context);
            }
        }
    }

    private static void createCrashFlag(@NonNull Context context) {
        try {
            File flagFile = new File(context.getFilesDir(), DID_APP_CRASH);
            FileOutputStream fos = new FileOutputStream(flagFile);
            fos.write("".getBytes());
            fos.close();
        } catch (IOException e) {
            AppAmbitLogger.e(TAG, "Error creating crash flag file", e);
        }
    }

    public static boolean didCrashInLastSession() {
        File flagFile = new File(context.getFilesDir(), DID_APP_CRASH);
        return flagFile.exists();
    }

    public static boolean hasCrashFiles(@NonNull Context context) {
        File[] files = context.getFilesDir().listFiles(
                (dir, name) -> name.startsWith("crash_") && name.endsWith(".json"));
        return files != null && files.length > 0;
    }

    @NonNull
    public static File getCrashFile(@NonNull Context context) {
        return new File(context.getFilesDir(), DID_APP_CRASH);
    }

    public static void clearCrashFile(Context context) {
        File crashFile = getCrashFile(context);
        if (crashFile.exists()) {
            crashFile.delete();
            AppAmbitLogger.d(TAG, "Crash file cleared");
        }
    }

}