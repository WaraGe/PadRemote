// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — v0.1.20 1×1 home-screen connection status widget provider (Android glue over HomeWidget rules).
package dev.warage.padremote;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.TypedValue;
import android.widget.RemoteViews;

/**
 * v0.1.20 home-screen 1×1 connection status widget: the round-trip time (ms) of ONE {@code
 * /api/status} request to the same explicitly chosen widget PC as the media widget, or "연결 확인
 * 필요" when the PC does not answer.
 *
 * <p>Same rules as the media widget ({@link HomeWidget}, JVM-tested): the target PC is resolved
 * from its own saved profile id — never the app's active connection — and a removed profile or
 * cleared token never falls back to another PC. One check is one attempt with no queue or retry;
 * the next attempt is the next tap / widget update. Tap opens the app on its connection/settings
 * tab ({@link HomeWidget#EXTRA_OPEN_SETTINGS}), where MainActivity asks for one fresh check.
 * No new permission is added: the receiver is not exported and only {@code INTERNET} /
 * {@code ACCESS_NETWORK_STATE} (already present) are used.
 */
public final class StatusWidgetProvider extends AppWidgetProvider {
  private static final int REQ_OPEN = 11;

  @Override
  public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
    if (context == null || appWidgetIds == null) return;
    for (int id : appWidgetIds) render(context, manager, id);
    checkAll(context);
  }

  /** Re-renders every placed status widget from the stored state (no network). */
  public static void refreshAll(Context context) {
    if (context == null) return;
    try {
      Context app = context.getApplicationContext();
      AppWidgetManager manager = AppWidgetManager.getInstance(app);
      renderAll(app, manager, appWidgetIds(app, manager));
    } catch (RuntimeException ignored) {
    }
  }

  /**
   * One {@code /api/status} attempt for the chosen widget PC, updating the stored ping / status
   * and every placed 1×1 widget. Never queued or retried; a check while one is already running in
   * this process is skipped (the running one renders the fresh result).
   */
  public static void checkAll(final Context context) {
    if (context == null) return;
    final Context app = context.getApplicationContext();
    synchronized (LOCK) {
      if (checking) return;
      checking = true;
    }
    final AppWidgetManager manager = AppWidgetManager.getInstance(app);
    if (appWidgetIds(app, manager).length == 0) {
      synchronized (LOCK) {
        checking = false;
      }
      return;
    }
    new Thread(
            () -> {
              try {
                runCheck(app, manager);
              } catch (RuntimeException ignored) {
                // A widget check must never crash the launcher process.
              } finally {
                synchronized (LOCK) {
                  checking = false;
                }
              }
            },
            "padremote-status-widget")
        .start();
  }

  private static final Object LOCK = new Object();
  private static boolean checking;

  private static void runCheck(Context app, AppWidgetManager manager) {
    int[] ids = appWidgetIds(app, manager);
    HomeWidget.Target target =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    if (!target.usable()) {
      RemotePrefs.setStatusWidgetStatus(app, HomeWidget.pingStatusForUnusable(target), "");
      RemotePrefs.setStatusWidgetPing(app, -1);
      renderAll(app, manager, ids);
      return;
    }
    final String identity = HomeWidget.targetIdentity(target);
    RemotePrefs.setStatusWidgetStatus(app, HomeWidget.PING_CHECKING, identity);
    renderAll(app, manager, ids);
    RemoteClient client =
        new RemoteClient(target.profile.host, target.profile.port, target.profile.token);
    RemoteProtocol.Reply reply = null;
    long elapsed = -1L;
    try {
      long start = SystemClock.elapsedRealtime();
      reply = client.status();
      elapsed = SystemClock.elapsedRealtime() - start;
    } catch (RuntimeException ignored) {
      reply = null;
    }
    // v0.1.21: if the chosen widget PC (or its address / token) changed while the request was in
    // flight, this result belongs to the old PC — drop it instead of storing it for the new one.
    HomeWidget.Target current =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    if (!identity.equals(HomeWidget.targetIdentity(current))) {
      RemotePrefs.resetStatusWidget(app);
      renderAll(app, manager, appWidgetIds(app, manager));
      return;
    }
    int status = HomeWidget.pingStatusAfter(reply);
    RemotePrefs.setStatusWidgetStatus(app, status, identity);
    RemotePrefs.setStatusWidgetPing(
        app, status == HomeWidget.PING_OK ? HomeWidget.pingMs(elapsed) : -1);
    renderAll(app, manager, appWidgetIds(app, manager));
  }

  private static int[] appWidgetIds(Context app, AppWidgetManager manager) {
    int[] ids = manager.getAppWidgetIds(new ComponentName(app, StatusWidgetProvider.class));
    return ids == null ? new int[0] : ids;
  }

  private static void renderAll(Context app, AppWidgetManager manager, int[] ids) {
    if (ids == null) return;
    for (int id : ids) render(app, manager, id);
  }

  private static void render(Context context, AppWidgetManager manager, int id) {
    if (context == null || manager == null) return;
    Context app = context.getApplicationContext();
    HomeWidget.Target target =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    int status =
        HomeWidget.initialPingStatus(
            target,
            RemotePrefs.statusWidgetStatus(app),
            RemotePrefs.statusWidgetId(app),
            RemotePrefs.statusWidgetAt(app),
            System.currentTimeMillis());
    int ping = RemotePrefs.statusWidgetPing(app);

    RemoteViews rv = new RemoteViews(app.getPackageName(), R.layout.padremote_status_widget);
    String value = HomeWidget.pingStatusText(status, ping);
    rv.setTextViewText(R.id.statusWidgetValue, value);
    rv.setTextViewText(R.id.statusWidgetName, HomeWidget.targetLabel(target));
    rv.setTextViewTextSize(
        R.id.statusWidgetValue,
        TypedValue.COMPLEX_UNIT_SP,
        status == HomeWidget.PING_OK ? 18f : 11f);
    rv.setOnClickPendingIntent(R.id.statusWidgetRoot, openSettingsIntent(app));
    rv.setOnClickPendingIntent(R.id.statusWidgetValue, openSettingsIntent(app));
    rv.setOnClickPendingIntent(R.id.statusWidgetName, openSettingsIntent(app));
    try {
      manager.updateAppWidget(id, rv);
    } catch (RuntimeException ignored) {
    }
  }

  private static PendingIntent openSettingsIntent(Context app) {
    Intent i = new Intent(app, MainActivity.class);
    i.setAction(HomeWidget.ACTION_OPEN_SETTINGS);
    // v0.1.21: SINGLE_TOP delivers the tap to the existing activity (onNewIntent) instead of
    // recreating it and resetting its state; the action lets MainActivity accept only its own
    // widget intent for the settings shortcut.
    i.setFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK
            | Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    i.putExtra(HomeWidget.EXTRA_OPEN_SETTINGS, true);
    int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    return PendingIntent.getActivity(app, REQ_OPEN, i, flags);
  }
}
