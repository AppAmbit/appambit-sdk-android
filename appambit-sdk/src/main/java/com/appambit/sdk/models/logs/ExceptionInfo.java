package com.appambit.sdk.models.logs;

import static com.appambit.sdk.utils.DateUtils.fromIsoUtc;
import com.appambit.sdk.AppConstants;
import com.appambit.sdk.SessionManager;
import com.appambit.sdk.utils.DateUtils;
import com.appambit.sdk.utils.JsonKey;
import com.appambit.sdk.crashFileGenerator.CrashFileGenerator;
import android.content.Context;
import androidx.annotation.NonNull;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.Date;

public class ExceptionInfo {
    @JsonKey("Type")
    private String type;
    @JsonKey("Message")
    private String message;
    @JsonKey("StackTrace")
    private String stackTrace;
    @JsonKey("Source")
    private String source;
    @JsonKey("InnerException")
    private String innerException;
    @JsonKey("FileNameFromStackTrace")
    private String fileNameFromStackTrace;
    @JsonKey("ClassFullName")
    private String classFullName;
    @JsonKey("LineNumberFromStackTrace")
    private long lineNumberFromStackTrace;
    @JsonKey("SessionId")
    private String sessionId;
    @JsonKey("CrashLogFile")
    private String crashLogFile;
    @JsonKey("CreatedAt")
    private Date createdAt;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public void setStackTrace(String stackTrace) {
        this.stackTrace = stackTrace;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getInnerException() {
        return innerException;
    }

    public void setInnerException(String innerException) {
        this.innerException = innerException;
    }

    public String getFileNameFromStackTrace() {
        return fileNameFromStackTrace;
    }

    public void setFileNameFromStackTrace(String fileNameFromStackTrace) {
        this.fileNameFromStackTrace = fileNameFromStackTrace;
    }

    public String getClassFullName() {
        return classFullName;
    }

    public void setClassFullName(String classFullName) {
        this.classFullName = classFullName;
    }

    public long getLineNumberFromStackTrace() {
        return lineNumberFromStackTrace;
    }

    public void setLineNumberFromStackTrace(long lineNumberFromStackTrace) {
        this.lineNumberFromStackTrace = lineNumberFromStackTrace;
    }

    public String getCrashLogFile() {
        return crashLogFile;
    }

    public void setCrashLogFile(String crashLogFile) {
        this.crashLogFile = crashLogFile;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    @NonNull
    public static ExceptionInfo fromException(Context context, Exception exception) {
        return fromThrowable(context, exception);
    }

    /** Same as {@link #fromException}, but also accepts {@link Error}s such as OutOfMemoryError. */
    @NonNull
    public static ExceptionInfo fromThrowable(Context context, Throwable exception) {
        ExceptionInfo exceptionInfo = new ExceptionInfo();
        assert exception != null;
        StackTraceElement[] frames = exception.getStackTrace();
        StackTraceElement top = frames.length > 0 ? frames[0] : null;
        String typeName = exception.getClass().getName();
        exceptionInfo.setType(typeName);
        exceptionInfo.setMessage(top != null ? top.getClassName() : typeName);
        exceptionInfo.setStackTrace(exception + "\n" + Arrays.toString(frames));
        exceptionInfo.setSource(top != null ? top.getClassName() : typeName);
        exceptionInfo.setInnerException(exception.getCause() != null ? exception.getCause().toString() : null);
        exceptionInfo.setClassFullName(top != null ? top.getClassName() : typeName);
        exceptionInfo.setFileNameFromStackTrace(top != null && top.getFileName() != null ? top.getFileName() : AppConstants.UNKNOWN_FILENAME);
        exceptionInfo.setLineNumberFromStackTrace(top != null ? top.getLineNumber() : 0);
        exceptionInfo.setCrashLogFile(CrashFileGenerator.generateCrashLog(context, exception));
        exceptionInfo.setSessionId(SessionManager.getSessionId());
        exceptionInfo.setCreatedAt(new Date());
        return exceptionInfo;
    }

    @NonNull
    public static ExceptionInfo fromJson(@NonNull JSONObject json) {
        ExceptionInfo info = new ExceptionInfo();
        info.type = json.optString("Type");
        info.message = json.optString("Message");
        info.stackTrace = json.optString("StackTrace");
        info.source = json.optString("Source");
        info.innerException = json.optString("InnerException");
        info.fileNameFromStackTrace = json.optString("FileNameFromStackTrace");
        info.classFullName = json.optString("ClassFullName");
        try {
            info.lineNumberFromStackTrace = Long.parseLong(json.optString("LineNumberFromStackTrace"));
        } catch (NumberFormatException e) {
            info.lineNumberFromStackTrace = 0;
        }
        info.crashLogFile = json.optString("CrashLogFile");
        info.sessionId = json.optString("SessionId");
        String dateString = json.optString("CreatedAt");
        try {
            info.createdAt = fromIsoUtc(dateString);
        } catch (Exception e) {
            info.createdAt = DateUtils.getUtcNow();
        }
        return info;
    }
}