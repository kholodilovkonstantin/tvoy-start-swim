# WorkManager создаёт свою базу данных Room через рефлексию — конструкторы нужно сохранить.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.InputMerger { public <init>(); }
# Glance-виджеты и их приёмники создаются системой по имени класса.
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { public <init>(); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { public <init>(); }
# Оплата RuStore подключается по имени класса (Billing.create).
-keep class ru.tvoystart.monetization.RuStoreBilling { public <init>(android.content.Context); }
