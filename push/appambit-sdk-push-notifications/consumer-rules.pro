# Extensions are loaded by name from <meta-data> with Class.forName, so R8 can't see them.
-keep class * implements com.appambit.sdk.IAppAmbitNotificationServiceExtension { <init>(); }
