package com.appambit.sdk;

import static com.appambit.sdk.utils.InternetConnection.hasInternetConnection;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.TypedArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.appambit.sdk.enums.ApiErrorType;
import com.appambit.sdk.services.ConsumerService;
import com.appambit.sdk.services.TokenService;
import com.appambit.sdk.services.interfaces.ApiService;
import com.appambit.sdk.services.interfaces.Storable;
import com.appambit.sdk.utils.AppAmbitLogger;
import com.appambit.sdk.utils.AppAmbitTaskFuture;
import com.appambit.sdk.utils.FileUtils;
import com.appambit.sdk.utils.StringUtils;

import java.util.ArrayList;
import java.util.List;

public final class AppAmbit {
    private static final String TAG = AppAmbit.class.getSimpleName();

    private static final Object TOKEN_LOCK = new Object();
    private static boolean isRefreshingToken = false;
    private static final List<Runnable> tokenWaiters = new ArrayList<>();
    private static String mAppKey;
    private static boolean isInitialized = false;
    private static boolean hasStartedSession = false;
    private static boolean isReadyForSendingBatches = false;
    private static int startedActivities = 0;
    private static int resumedActivities = 0;
    private static boolean foreground = false;
    private static boolean isWaitingPause = false;
    private static boolean wasOffline;
    private static final long ACTIVITY_DELAY = 700;
    private static String lastPageClassName = null;

    private AppAmbit() {
    }

    public static String getAppKey() {
        return mAppKey;
    }

    public static boolean isInitialized() {
        return isInitialized;
    }

    static void safeRun(@Nullable Runnable r) {
        if (r == null)
            return;
        try {
            r.run();
        } catch (Throwable t) {
            AppAmbitLogger.e(TAG, "Callback threw", t);
        }
    }

    private static void finishTokenOperation(boolean success) {
        List<Runnable> callbacks;
        synchronized (TOKEN_LOCK) {
            isRefreshingToken = false;
            callbacks = new ArrayList<>(tokenWaiters);
            tokenWaiters.clear();
        }
        for (Runnable r : callbacks)
            safeRun(r);
        if (!success) {
            AppAmbitLogger.d(TAG, "Token operation failed; callbacks executed to allow offline operation");
        }
    }

    public static void start(Context context, String appKey) {
        AppAmbitLogger.init(context);
        mAppKey = appKey;
        if (!isInitialized) {
            CrashHandler.initialize(context);
            // The lifecycle callbacks must be registered only once every service is wired.
            // Registering first leaves a window (and, if onStartApp throws and the host app
            // swallows it, a permanent state) where a lifecycle event reaches facades that
            // were never initialized.
            onStartApp(context);
            registerLifecycleObserver(context);
            isInitialized = true;
            AppAmbitLogger.d(TAG, "onCreate (App Level)");
        }
    }

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable pauseRunnable = () -> {
        if (resumedActivities == 0 && foreground && isWaitingPause) {
            foreground = false;
            AppAmbitLogger.d(TAG, "onPause (App in background)");
            onSleep();
        }
        isWaitingPause = false;
    };

    private static void registerLifecycleObserver(@NonNull Context context) {
        Application app = (Application) context.getApplicationContext();
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                if (startedActivities == 0) {
                    AppAmbitLogger.d(TAG, "onStart (Foreground)");
                }
                startedActivities++;
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
                resumedActivities++;

                if (isWaitingPause) {
                    handler.removeCallbacks(pauseRunnable);
                    isWaitingPause = false;
                }

                if (!foreground) {
                    foreground = true;
                    AppAmbitLogger.d(TAG, "onResume (App in foreground)");
                    onResumeApp();
                }

                trackPageChange(activity);
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
                resumedActivities = Math.max(0, resumedActivities - 1);

                if (resumedActivities == 0) {
                    isWaitingPause = true;
                    handler.postDelayed(pauseRunnable, ACTIVITY_DELAY);
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                startedActivities = Math.max(0, startedActivities - 1);

                if (startedActivities == 0 && !activity.isChangingConfigurations()) {
                    AppAmbitLogger.d(TAG, "onStop (App in background)");
                    onEnd();
                }
            }

            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle bundle) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
                if (startedActivities == 0 && resumedActivities == 0 && !activity.isChangingConfigurations()) {
                    AppAmbitLogger.d(TAG, "onDestroy (App Level)");
                }
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }
        });
    }

    private static void InitializeServices(Context context) {
        ServiceLocator.initialize(context);
        FileUtils.initialize(context);
        Analytics.Initialize(ServiceLocator.getStorageService(), ServiceLocator.getExecutorService(),
                ServiceLocator.getApiService());
        SessionManager.initialize(ServiceLocator.getApiService(), ServiceLocator.getExecutorService(),
                ServiceLocator.getStorageService());
        ConsumerService.initialize(ServiceLocator.getStorageService(), ServiceLocator.getAppInfoService(),
                ServiceLocator.getApiService());
        TokenService.initialize(ServiceLocator.getStorageService());
        CmsQuery.initialize(ServiceLocator.getApiService(), ServiceLocator.getExecutorService());
        RemoteConfig.initialize(ServiceLocator.getExecutorService(), ServiceLocator.getApiService(),
                ServiceLocator.getStorageService(), ServiceLocator.getAppInfoService());
        BreadcrumbManager.initialize(ServiceLocator.getApiService(), ServiceLocator.getExecutorService(),
                ServiceLocator.getStorageService());
        AppAmbitDb.initialize(ServiceLocator.getDbService());
        CloudCode.initialize(ServiceLocator.getCloudCodeService());
    }

    private static void onStartApp(Context context) {
        InitializeServices(context);
        registerNetworkCallback(context);
        initializeConsumer();
        ConsumerService.updateConsumer(null, null);

        hasStartedSession = true;
        final Runnable batchesTasks = () -> {
            Analytics.sendBatchesEvents();
            Crashes.sendBatchesLogs();
            BreadcrumbManager.sendBatchBreadcrumbs();
        };
        Crashes.Initialize();
        Crashes.loadCrashFileIfExists(context);

        boolean hadCrash = CrashHandler.hasCrashFiles(context);
        AppAmbitLogger.d(TAG, "[DEBUG] onStartApp: hadCrash=" + hadCrash + " streamCrashSessionsOnly=" + BreadcrumbManager.streamCrashSessionsOnly);

        if (hadCrash) {
            BreadcrumbManager.loadBreadcrumbsFromFileAsync(() -> {
                SessionManager.sendBatchSessions(batchesTasks);
            });
        } else {
            BreadcrumbManager.clearAllCachedBreadcrumbs(() -> SessionManager.sendBatchSessions(batchesTasks));
        }
    }

    private static void initializeConsumer() {
        if (!Analytics.isManualSessionEnabled()) {
            SessionManager.saveSessionEndToDatabaseIfExist();
        }

        Runnable initializeTasks = () -> {
            if (Analytics.isManualSessionEnabled()) {
                AppAmbitLogger.d(TAG, "Manual session management is enabled");
                return;
            }
            Runnable initializeSession = () -> {
                SessionManager.sendEndSessionFromFile();

                AppAmbitTaskFuture<String> sessionFuture = SessionManager.startSession();

                sessionFuture.then(sessionId -> {
                    AppAmbitTaskFuture<Boolean> configFuture = RemoteConfig.fetchAndStoreConfig();
                    configFuture.then(success -> {
                        AppAmbitLogger.d(TAG, "RemoteConfig fetched. streamCrashSessionsOnly="
                                + BreadcrumbManager.streamCrashSessionsOnly);
                        BreadcrumbManager.addAsync(BreadcrumbsConstants.onStart);
                    });
                    configFuture.onError(error -> {
                        AppAmbitLogger.e(TAG, "fetchAndStoreConfig failed, using cached mode", error);
                        BreadcrumbManager.addAsync(BreadcrumbsConstants.onStart);
                    });
                });

                sessionFuture.onError(error -> {
                    AppAmbitLogger.e(TAG, "Failed to start session before adding breadcrumb.", error);
                });
            };
            SessionManager.sendEndSessionFromDatabase(initializeSession);
        };
        if (!tokenIsValid()) {
            getNewToken(null);
            initializeTasks.run();
        } else {
            initializeTasks.run();
        }
    }

    private static void onSleep() {
        if (!Analytics.isManualSessionEnabled()) {
            BreadcrumbManager.saveToFile(BreadcrumbsConstants.onPause);
            SessionManager.saveEndSession();
        }
    }

    private static void onEnd() {
        if (!Analytics.isManualSessionEnabled()) {
            BreadcrumbManager.saveToFile(BreadcrumbsConstants.onPause);
            SessionManager.saveEndSession();
        }
    }

    private static void onResumeApp() {
        if (Analytics.isManualSessionEnabled() || !isReadyForSendingBatches) {
            isReadyForSendingBatches = true;
            return;
        }

        Runnable resumeTasks = () -> {
            if (!Analytics.isManualSessionEnabled() && isInitialized) {
                SessionManager.removeSavedEndSession();
            }

            Runnable finalResumeTasks = () -> {
                Crashes.sendBatchesLogs();
                Analytics.sendBatchesEvents();
                if (!BreadcrumbManager.streamCrashSessionsOnly) {
                    BreadcrumbManager.loadBreadcrumbsFromFile();
                }
                BreadcrumbManager.sendBatchBreadcrumbs();
            };

            AppAmbitTaskFuture<Boolean> configFuture = RemoteConfig.fetchAndStoreConfig();
            configFuture.then(success -> {
                AppAmbitLogger.d(TAG, "onResume: RemoteConfig fetched. streamCrashSessionsOnly="
                        + BreadcrumbManager.streamCrashSessionsOnly);
                finalResumeTasks.run();
            });
            configFuture.onError(error -> {
                AppAmbitLogger.e(TAG, "onResume: fetchAndStoreConfig failed, using cached mode", error);
                finalResumeTasks.run();
            });
        };

        if (!tokenIsValid()) {
            getNewToken(null);
            resumeTasks.run();
        } else {
            resumeTasks.run();
        }

        BreadcrumbManager.addAsync(BreadcrumbsConstants.onResume);
    }

    private static void registerNetworkCallback(@NonNull Context context) {
        ConnectivityManager connectivityManager = (ConnectivityManager) context
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null)
            return;

        wasOffline = !hasInternetConnection(context);

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();

        connectivityManager.registerNetworkCallback(request, new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                super.onAvailable(network);
                if (!wasOffline)
                    return;
                AppAmbitLogger.d(TAG, "Internet connection available");
                new Handler().postDelayed(() -> {
                    if (!hasInternetConnection(context) || Analytics.isManualSessionEnabled()) {
                        return;
                    }
                    wasOffline = false;
                    try {
                        InitializeServices(context);
                        final Runnable batchTasks = () -> {
                            Crashes.sendBatchesLogs();
                            Analytics.sendBatchesEvents();
                            BreadcrumbManager.sendBatchBreadcrumbs();
                        };
                        final Runnable connectionTasks = () -> {
                            Runnable finalConnectionTasks = () -> {
                                Crashes.loadCrashFileIfExists(context);
                                SessionManager.sendEndSessionFromDatabase(null);
                                SessionManager.sendStartSessionIfExist();
                                SessionManager.sendBatchSessions(batchTasks);
                                ConsumerService.updateConsumer(null, null);
                                if (!BreadcrumbManager.streamCrashSessionsOnly) {
                                    BreadcrumbManager.loadBreadcrumbsFromFile();
                                }
                                BreadcrumbManager.addAsync(BreadcrumbsConstants.online);
                            };
                            AppAmbitTaskFuture<Boolean> configFuture = RemoteConfig.fetchAndStoreConfig();
                            configFuture.then(success -> {
                                AppAmbitLogger.d(TAG, "onAvailable: RemoteConfig fetched. streamCrashSessionsOnly="
                                        + BreadcrumbManager.streamCrashSessionsOnly);
                                finalConnectionTasks.run();
                            });
                            configFuture.onError(error -> {
                                AppAmbitLogger.e(TAG, "onAvailable: fetchAndStoreConfig failed, using cached mode", error);
                                finalConnectionTasks.run();
                            });
                        };
                        getNewToken(connectionTasks);
                    } catch (Exception e) {
                        AppAmbitLogger.d(TAG, "Error on connectivity restored " + e);
                    }
                }, 3000);
            }

            @Override
            public void onLost(@NonNull Network network) {
                super.onLost(network);
                wasOffline = true;
                BreadcrumbManager.saveToFile(BreadcrumbsConstants.offline);
                AppAmbitLogger.d(TAG, "Internet connection lost");
            }
        });
    }

    private static boolean tokenIsValid() {
        String token = ServiceLocator.getApiService().getToken();
        return !StringUtils.isNullOrBlank(token);
    }

    private static void getNewToken(@Nullable Runnable onSuccess) {
        synchronized (TOKEN_LOCK) {
            if (isRefreshingToken) {
                if (onSuccess != null)
                    tokenWaiters.add(onSuccess);
                AppAmbitLogger.d(TAG, "Token operation in progress, callback queued");
                return;
            }
            isRefreshingToken = true;
            if (onSuccess != null)
                tokenWaiters.add(onSuccess);
        }

        if (tokenIsValid()) {
            AppAmbitLogger.d(TAG, "Token already valid; skipping refresh");
            finishTokenOperation(true);
            return;
        }

        final ApiService api = ServiceLocator.getApiService();
        final Storable storage = ServiceLocator.getStorageService();

        String consumerId = null;
        try {
            ConsumerService.updateAppKeyIfNeeded(mAppKey);
            consumerId = storage.getConsumerId();
        } catch (Exception e) {
            AppAmbitLogger.w(TAG, "Error reading consumerId", e);
        }

        if (!StringUtils.isNullOrBlank(consumerId)) {
            final AppAmbitTaskFuture<ApiErrorType> future = api.GetNewToken();
            future.then(result -> {
                boolean ok = (result == ApiErrorType.None);
                AppAmbitLogger.d(TAG, "GetNewToken finished: " + result);
                finishTokenOperation(ok);
            });
            future.onError(error -> {
                AppAmbitLogger.e(TAG, "GetNewToken error", error);
                finishTokenOperation(true);
            });
            return;
        }

        final AppAmbitTaskFuture<ApiErrorType> createFuture = ConsumerService.createConsumer();
        createFuture.then(createResult -> {
            if (createResult != ApiErrorType.None) {
                AppAmbitLogger.e(TAG, "CreateConsumer failed: " + createResult);
                finishTokenOperation(true);
                return;
            }
            AppAmbitLogger.d(TAG, "Consumer successfully created, requesting token...");
            final AppAmbitTaskFuture<ApiErrorType> ft = api.GetNewToken();
            ft.then(res -> {
                boolean ok = (res == ApiErrorType.None);
                AppAmbitLogger.d(TAG, "GetNewToken after create finished: " + res);
                finishTokenOperation(ok);
            });
            ft.onError(err -> {
                AppAmbitLogger.e(TAG, "GetNewToken after create error", err);
                finishTokenOperation(true);
            });
        });
        createFuture.onError(err -> {
            AppAmbitLogger.e(TAG, "CreateConsumer error", err);
            finishTokenOperation(true);
        });
    }

    private static void trackPageChange(@NonNull Activity activity) {
        if (isDialogLike(activity))
            return;
        String className = activity.getClass().getName();
        if (lastPageClassName == null) {
            lastPageClassName = className;
            return;
        }
        if (!className.equals(lastPageClassName)) {
            String previousDisplay = simpleNameOf(lastPageClassName);
            String currentDisplay = activity.getClass().getSimpleName();
            BreadcrumbManager.addAsync(BreadcrumbsConstants.onDisappear + ": " + previousDisplay);
            lastPageClassName = className;
            BreadcrumbManager.addAsync(BreadcrumbsConstants.onAppear + ": " + currentDisplay);
        }
    }

    // Internal SDK method – not part of the public API.
    // Used only for hybrid platform integrations.
    public static void addBreadcrumb(String name) {
        BreadcrumbManager.addAsync(name);
    }

    private static boolean isDialogLike(@NonNull Activity activity) {
        try {
            int[] attrs = new int[] { android.R.attr.windowIsTranslucent, android.R.attr.windowIsFloating };
            TypedArray ta = activity.getTheme().obtainStyledAttributes(attrs);
            boolean translucent = ta.getBoolean(0, false);
            boolean floating = ta.getBoolean(1, false);
            ta.recycle();
            return translucent || floating;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String simpleNameOf(@NonNull String fqcn) {
        int i = fqcn.lastIndexOf('.');
        return i >= 0 ? fqcn.substring(i + 1) : fqcn;
    }
}
