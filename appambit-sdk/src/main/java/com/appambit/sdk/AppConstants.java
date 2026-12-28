package com.appambit.sdk;

public class AppConstants {
    public static final String DATABASE_NAME = "AppAmbit.db";
    public static final int DB_VERSION = 3;
    public static final String NO_STACK_TRACE_AVAILABLE  = "NoStackTraceAvailable";
    public static String UNKNOWN_FILENAME = "UnknownFileName";
    public static final String UNKNOWN_CLASS = "UnknownClass";
    public static final int TRACK_EVENT_NAME_MAX_LIMIT = 80;
    public static final int TRACK_EVENT_MAX_PROPERTY_LIMIT = 20;
    public static final int TRACK_EVENT_PROPERTY_MAX_CHARACTERS = 80;
    // The backend rejects the whole log batch when a stack trace is longer than this.
    public static final int STACK_TRACE_MAX_CHARACTERS = 65535;
    public static final String DID_APP_CRASH = "did_app_crash.json";
    public static final String LIVE_SESSION_STREAMING = "live_session_streaming";
    public static final String baseUrlSdk = "https://appambit.com/api";
    public static final String baseUrlCms = "https://cms.appambit.com/api/v1";
    public static final int CLOUD_CODE_TIMEOUT_MILLIS = 60000;
}
