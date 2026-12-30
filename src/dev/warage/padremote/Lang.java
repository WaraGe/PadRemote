// SPDX-License-Identifier: GPL-3.0-only
package dev.warage.padremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java localization core for PadRemote (v0.2.2): six supported languages
 * (ko, en, zh, ja, ru, th), automatic device-locale detection with an English fallback for any
 * unsupported locale, and an in-memory translation table shared by the Android UI and the desktop
 * JVM tests.
 *
 * <p>No Android imports: the activity/service/tile layers read SharedPreferences and the device
 * locale themselves and pass the values to {@link #resolve(ChoiceStore, String)}.
 */
public final class Lang {
  /** SharedPreferences file and key the manual language choice is stored under. */
  public static final String PREFS = "ui";
  public static final String KEY = "lang";

  /** Stored value meaning "follow the device language". */
  public static final String AUTO = "system";
  /** Fallback for device locales outside the six supported languages. */
  public static final String FALLBACK = "en";
  /** v0.0.4: age-bucket Lang keys used by ProfileStatus and the "last success" captions. */
  public static final String TIME_JUST = "time_just";
  public static final String TIME_MIN = "time_min";
  public static final String TIME_HOUR = "time_hour";
  public static final String TIME_DAY = "time_day";

  /** Supported language codes in menu order. */
  public static final List<String> SUPPORTED =
      Collections.unmodifiableList(Arrays.asList("ko", "en", "zh", "ja", "ru", "th"));

  private static final int KO = 0, EN = 1, ZH = 2, JA = 3, RU = 4, TH = 5;

  /** Minimal preference reader so the resolve logic is testable without Android. */
  public interface ChoiceStore {
    String getString(String key, String defaultValue);
  }

  private static volatile String current = FALLBACK;

  private static final Map<String, String[]> TABLE = new LinkedHashMap<>();

  private static void row(
      String key, String ko, String en, String zh, String ja, String ru, String th) {
    TABLE.put(key, new String[] {ko, en, zh, ja, ru, th});
  }

  static {
    // ---- shared pills / states ----
    row("checking", "확인 중…", "Checking…", "检查中…", "確認中…", "Проверка…", "กำลังตรวจสอบ…");
    row("pill_allowed", "허용됨", "Allowed", "已允许", "許可済み", "Разрешено", "อนุญาตแล้ว");
    row("pill_denied", "미허용", "Not allowed", "未允许", "未許可", "Не разрешено", "ยังไม่อนุญาต");
    row("pill_on", "켜짐", "On", "开启", "オン", "Вкл.", "เปิด");
    row("pill_off", "꺼짐", "Off", "关闭", "オフ", "Выкл.", "ปิด");
    row("pill_connected", "연결됨", "Connected", "已连接", "接続済み", "Подключено", "เชื่อมต่อแล้ว");
    row("pill_need_permission", "권한 필요", "Permission needed", "需要权限", "権限が必要", "Нужны права", "ต้องขอสิทธิ์");
    row("pill_in_use", "사용 중", "Enabled", "使用中", "使用中", "Включено", "ใช้งานอยู่");
    row("pill_google_disabled", "사용 중지됨", "Disabled", "已停用", "無効", "Отключено", "ปิดใช้งาน");
    row("pill_not_installed", "설치 안 됨", "Not installed", "未安装", "未インストール", "Не установлено", "ยังไม่ได้ติดตั้ง");
    row("pill_unset", "미설정", "Not set", "未设置", "未設定", "Не задано", "ยังไม่ได้ตั้งค่า");
    row("pill_other_app", "다른 앱", "Other app", "其他应用", "他のアプリ", "Другое приложение", "แอปอื่น");
    row("pill_absent", "없음", "Absent", "不存在", "なし", "Нет", "ไม่มี");
    row("pill_inactive", "비활성", "Inactive", "已停用", "無効", "Неактивно", "ปิดใช้งาน");
    row("pill_active", "활성", "Active", "已启用", "有効", "Активно", "ใช้งาน");
    row("pill_running", "실행 중", "Running", "运行中", "実行中", "Работает", "กำลังทำงาน");
    row("pill_standby", "대기 중", "Standby", "待机中", "待機中", "В ожидании", "รอพร้อม");
    row("pill_reconnecting", "재연결 중", "Reconnecting", "重新连接中", "再接続中", "Переподключение", "กำลังเชื่อมต่อใหม่");

    // ---- accessibility ----
    row("a11y_refresh", "상태 새로고침", "Refresh status", "刷新状态", "状態を更新", "Обновить состояние", "รีเฟรชสถานะ");
    row("a11y_check_row", "{1}, {2}, 눌러서 다시 확인", "{1}, {2}, tap to check again", "{1}，{2}，点按重新检查", "{1}、{2}、タップして再確認", "{1}, {2}, нажмите, чтобы проверить снова", "{1}, {2}, แตะเพื่อตรวจสอบอีกครั้ง");
    row("a11y_icon_selected", "{1} 아이콘, 선택됨", "{1} icon, selected", "{1} 图标，已选择", "{1} アイコン、選択中", "Значок «{1}», выбран", "ไอคอน {1} ถูกเลือก");
    row("a11y_icon_unselected", "{1} 아이콘, 눌러서 선택", "{1} icon, tap to select", "{1} 图标，点按选择", "{1} アイコン、タップして選択", "Значок «{1}», нажмите, чтобы выбрать", "ไอคอน {1} แตะเพื่อเลือก");
    row("a11y_expanded", "{1}, 펼쳐짐", "{1}, expanded", "{1}，已展开", "{1}、展開済み", "{1}, раскрыто", "{1} ขยายแล้ว");
    row("a11y_collapsed", "{1}, 접힘", "{1}, collapsed", "{1}，已折叠", "{1}、折りたたみ済み", "{1}, свёрнуто", "{1} ยุบแล้ว");
    row("a11y_lang_selected", "{1}, 선택됨", "{1}, selected", "{1}，已选择", "{1}、選択中", "{1}, выбран", "{1} ถูกเลือก");
    row("a11y_lang_unselected", "{1}, 눌러서 선택", "{1}, tap to select", "{1}，点按选择", "{1}、タップして選択", "{1}, нажмите, чтобы выбрать", "{1} แตะเพื่อเลือก");

    // ---- header / footer ----
    row("theme_to_light", "라이트 테마로 전환", "Switch to light theme", "切换到浅色主题", "ライトテーマに切り替え", "Переключить на светлую тему", "สลับเป็นธีมสว่าง");
    row("theme_to_dark", "다크 테마로 전환", "Switch to dark theme", "切换到深色主题", "ダークテーマに切り替え", "Переключить на тёмную тему", "สลับเป็นธีมมืด");
    row("back_busy_toast", "작업이 진행 중이에요. 끝날 때까지 기다려 주세요.", "Work in progress. Please wait until it finishes.", "任务正在进行中，请等待完成。", "処理中です。終わるまでお待ちください。", "Идёт работа. Подождите до завершения.", "กำลังดำเนินการ โปรดรอจนเสร็จ");

    // ---- STATUS card ----
    row("status_title", "지금 상태", "Current status", "当前状态", "現在の状態", "Текущее состояние", "สถานะปัจจุบัน");
    row("status_summary", "항목을 누르면 그 항목을 바로 다시 확인하고, 부족하면 고치는 방법을 안내해요.", "Tap an item to re-check it right away; if something is missing, you'll see how to fix it.", "点按项目可立即重新检查；如有不足，会提示修复方法。", "項目をタップするとすぐに再確認し、不足があれば直し方を案内します。", "Нажмите на пункт, чтобы сразу перепроверить его; если чего-то не хватает, появится подсказка, как исправить.", "แตะรายการเพื่อตรวจสอบซ้ำทันที และหากยังไม่พร้อมจะแนะนำวิธีแก้ไข");
    row("status_checking_badge", "점검 중…", "Checking…", "检查中…", "確認中…", "Проверка…", "กำลังตรวจสอบ…");
    row("status_loading_caption", "상태를 확인하는 중…", "Reading status…", "正在检查状态…", "状態を確認中…", "Чтение состояния…", "กำลังตรวจสอบสถานะ…");
    row("root_guide", "Shark-en v2.6.1로 임시 루팅하고 KernelSU v3.3.1에서 PadRemote의 su 요청을 허용하세요.", "Temporarily root with Shark-en v2.6.1 and allow PadRemote's su request in KernelSU v3.3.1.", "请用 Shark-en v2.6.1 临时 root，并在 KernelSU v3.3.1 中允许 PadRemote 的 su 请求。", "Shark-en v2.6.1 で一時 root し、KernelSU v3.3.1 で PadRemote の su リクエストを許可してください。", "Временно получите root через Shark-en v2.6.1 и разрешите запрос su для PadRemote в KernelSU v3.3.1.", "ทำ root ชั่วคราวด้วย Shark-en v2.6.1 และอนุญาตคำขอ su ของ PadRemote ใน KernelSU v3.3.1");
    row("status_root_needed_title", "임시 루팅(su)이 필요해요", "Temporary root (su) is required", "需要临时 root（su）", "一時 root（su）が必要です", "Нужен временный root (su)", "ต้องมี root ชั่วคราว (su)");
    row("status_read_failed_title", "상태 확인 실패", "Could not read status", "状态检查失败", "状態の確認に失敗", "Не удалось прочитать состояние", "ตรวจสอบสถานะไม่สำเร็จ");
    row("status_google_disabled_title", "HeyTap 앱스토어가 Google 앱을 비활성화했을 수 있어요", "HeyTap App Market may have disabled the Google app", "HeyTap 应用商店可能已停用 Google 应用", "HeyTap アプリストアが Google アプリを無効にした可能性があります", "HeyTap App Market мог отключить приложение Google", "HeyTap App Market อาจปิดใช้งานแอป Google ไปแล้ว");
    row("status_google_disabled_body", "사용 중지된 Google 패키지: {1}\nSETUP의 [Google 앱 사용 설정] 또는 [순정 복구] 뒤 다시 확인하세요.", "Disabled Google packages: {1}\nUse [Enable Google app] or [Restore stock] in SETUP, then check again.", "已停用的 Google 软件包：{1}\n请使用 SETUP 中的[启用 Google 应用]或[恢复原厂]后再检查。", "無効になっている Google パッケージ: {1}\nSETUP の [Google アプリを有効にする] または [純正に復元] の後に再確認してください。", "Отключённые пакеты Google: {1}\nНажмите [Включить приложение Google] или [Восстановить заводские] в SETUP и проверьте снова.", "แพ็กเกจ Google ที่ถูกปิดใช้งาน: {1}\nกด [เปิดใช้งานแอป Google] หรือ [คืนค่าต้นฉบับ] ใน SETUP แล้วตรวจสอบอีกครั้ง");
    row("status_market_caption", "HeyTap 앱스토어 점검은 읽기 전용이에요. 백그라운드에서 다른 앱을 강제로 끄지 않아요.", "The HeyTap App Market check is read-only. It never force-stops other apps in the background.", "HeyTap 应用商店检查为只读，不会在后台强制关闭其他应用。", "HeyTap アプリストアの確認は読み取り専用です。バックグラウンドで他のアプリを強制終了しません。", "Проверка HeyTap App Market только на чтение: приложения в фоне принудительно не закрываются.", "การตรวจสอบ HeyTap App Market เป็นแบบอ่านอย่างเดียว ไม่บังคับปิดแอปอื่นในเบื้องหลัง");
    row("status_refresh_caption", "각 항목을 누르면 그 항목만 다시 확인해요. 오른쪽 위 새로고침은 전체를 다시 읽어요.", "Tap an item to re-check only that item. The refresh button at the top right re-reads everything.", "点按项目只会重新检查该项目；右上角刷新会重新读取全部。", "項目をタップするとその項目だけ再確認します。右上の更新は全体を読み直します。", "Нажатие на пункт перепроверяет только его. Кнопка обновления справа вверху перечитывает всё.", "แตะรายการเพื่อตรวจสอบเฉพาะรายการนั้น ปุ่มรีเฟรชมุมขวาบนจะอ่านทั้งหมดใหม่");
    row("fix_open_notification_settings", "알림 설정 열기", "Open notification settings", "打开通知设置", "通知設定を開く", "Открыть настройки уведомлений", "เปิดการตั้งค่าการแจ้งเตือน");
    row("fix_open_market_settings", "HeyTap 앱스토어 설정 열기", "Open HeyTap App Market settings", "打开 HeyTap 应用商店设置", "HeyTap アプリストアの設定を開く", "Открыть настройки HeyTap App Market", "เปิดการตั้งค่า HeyTap App Market");
    row("item_root", "임시 루팅 (su)", "Temporary root (su)", "临时 root（su）", "一時 root（su）", "Временный root (su)", "root ชั่วคราว (su)");
    row("item_notif", "알림 권한", "Notification permission", "通知权限", "通知の権限", "Разрешение на уведомления", "สิทธิ์การแจ้งเตือน");
    row("item_google", "Google 앱", "Google app", "Google 应用", "Google アプリ", "Приложение Google", "แอป Google");
    row("item_assistant", "기본 어시스턴트", "Default assistant", "默认助理", "デフォルトのアシスタント", "Ассистент по умолчанию", "ผู้ช่วยเริ่มต้น");
    row("item_screen", "화면 읽기", "Screen reading", "屏幕读取", "画面読み取り", "Чтение экрана", "การอ่านหน้าจอ");
    row("item_breeno", "Breeno", "Breeno", "Breeno", "Breeno", "Breeno", "Breeno");
    row("item_market", "HeyTap 앱스토어", "HeyTap App Market", "HeyTap 应用商店", "HeyTap アプリストア", "HeyTap App Market", "HeyTap App Market");
    row("item_watch", "Breeno 로그 감시", "Breeno log watcher", "Breeno 日志监视", "Breeno ログ監視", "Наблюдение за журналом Breeno", "ตัวเฝ้าดูบันทึก Breeno");
    row("item_warm", "빠른 호출", "Fast call", "快速调用", "高速呼び出し", "Быстрый вызов", "การเรียกเร็ว");

    // ---- STATUS checklist rows ----
    row("sc_root_ok_title", "임시 루팅 (su) 연결됨", "Temporary root (su) connected", "临时 root（su）已连接", "一時 root（su）接続済み", "Временный root (su) подключён", "root ชั่วคราว (su) เชื่อมต่อแล้ว");
    row("sc_root_ok_msg", "su 명령이 정상 동작해요. SETUP과 TRIGGERS를 쓸 수 있어요.", "su commands work. SETUP and TRIGGERS are available.", "su 命令正常，可使用 SETUP 和 TRIGGERS。", "su コマンドが正常に動作しています。SETUP と TRIGGERS を使えます。", "Команды su работают. Доступны SETUP и TRIGGERS.", "คำสั่ง su ทำงานได้ ใช้ SETUP และ TRIGGERS ได้");
    row("sc_notif_granted_title", "알림 권한이 허용됐어요", "Notification permission granted", "通知权限已允许", "通知の権限が許可されました", "Разрешение на уведомления предоставлено", "อนุญาตสิทธิ์การแจ้งเตือนแล้ว");
    row("sc_notif_granted_msg", "감시 알림과 결과 알림을 표시할 수 있어요.", "Watcher and result notifications can be shown.", "可以显示监视和结果通知。", "監視通知と結果通知を表示できます。", "Можно показывать уведомления наблюдения и результата.", "สามารถแสดงการแจ้งเตือนตัวเฝ้าดูและผลลัพธ์ได้");
    row("sc_notif_perm_ok_off_title", "권한은 허용됐지만 알림이 꺼져 있어요", "Permission is allowed, but notifications are off", "权限已允许，但通知已关闭", "権限は許可されていますが通知がオフです", "Разрешение есть, но уведомления отключены", "อนุญาตสิทธิ์แล้วแต่การแจ้งเตือนปิดอยู่");
    row("sc_notif_perm_ok_off_msg", "알림 설정 화면에서 PadRemote 알림을 켜 주세요.", "Turn on PadRemote notifications in notification settings.", "请在通知设置中开启 PadRemote 通知。", "通知設定で PadRemote の通知をオンにしてください。", "Включите уведомления PadRemote в настройках уведомлений.", "เปิดการแจ้งเตือน PadRemote ในการตั้งค่าการแจ้งเตือน");
    row("sc_notif_denied_title", "알림 권한이 허용되지 않았어요", "Notification permission not granted", "通知权限未允许", "通知の権限が許可されていません", "Разрешение на уведомления не предоставлено", "ยังไม่ได้อนุญาตสิทธิ์การแจ้งเตือน");
    row("sc_notif_denied_msg", "알림 없이도 감시는 동작해요. 행을 다시 누르면 권한을 다시 요청하거나 알림 설정 화면을 열게요.", "The watcher still works without notifications. Tap the row again to request permission again or open notification settings.", "即使没有通知，监视也能运行。再次点按该行可重新请求权限或打开通知设置。", "通知がなくても監視は動作します。行をもう一度タップすると、権限の再要求または通知設定画面を開きます。", "Наблюдение работает и без уведомлений. Нажмите на строку снова, чтобы запросить разрешение или открыть настройки уведомлений.", "ตัวเฝ้าดูยังทำงานได้แม้ไม่มีการแจ้งเตือน แตะแถวอีกครั้งเพื่อขอสิทธิ์หรือเปิดการตั้งค่าการแจ้งเตือน");
    row("sc_settings_open_failed_title", "설정 화면을 열지 못했어요", "Could not open settings", "无法打开设置界面", "設定画面を開けませんでした", "Не удалось открыть настройки", "เปิดหน้าการตั้งค่าไม่สำเร็จ");
    row("sc_settings_open_failed_msg", "시스템 설정 > 앱 > PadRemote > 알림에서 직접 허용해 주세요.", "Allow it manually in System settings > Apps > PadRemote > Notifications.", "请在 系统设置 > 应用 > PadRemote > 通知 中手动允许。", "システム設定 > アプリ > PadRemote > 通知 で手動で許可してください。", "Разрешите вручную: Настройки > Приложения > PadRemote > Уведомления.", "อนุญาตด้วยตนเองที่ การตั้งค่าระบบ > แอป > PadRemote > การแจ้งเตือน");
    row("sc_notif_off_title", "알림이 꺼져 있어요", "Notifications are off", "通知已关闭", "通知がオフです", "Уведомления отключены", "การแจ้งเตือนปิดอยู่");
    row("sc_notif_off_msg", "시스템 알림 설정에서 PadRemote 알림을 켜 주세요. (감시 자체는 계속 동작해요.)", "Turn on PadRemote notifications in system notification settings. (The watcher keeps working.)", "请在系统通知设置中开启 PadRemote 通知。（监视本身仍会运行。）", "システムの通知設定で PadRemote の通知をオンにしてください。(監視自体は動作を続けます)", "Включите уведомления PadRemote в системных настройках. (Наблюдение продолжает работать.)", "เปิดการแจ้งเตือน PadRemote ในการตั้งค่าการแจ้งเตือนของระบบ (ตัวเฝ้าดูยังทำงานต่อไป)");
    row("sc_notif_need_title", "알림 권한이 필요해요", "Notification permission is needed", "需要通知权限", "通知の権限が必要です", "Нужно разрешение на уведомления", "ต้องมีสิทธิ์การแจ้งเตือน");
    row("sc_notif_settings_msg", "알림 설정 화면에서 PadRemote 알림을 허용으로 바꿔 주세요.", "Allow PadRemote notifications in notification settings.", "请在通知设置中将 PadRemote 通知设为允许。", "通知設定で PadRemote の通知を許可に変えてください。", "Разрешите уведомления PadRemote в настройках уведомлений.", "เปลี่ยนการแจ้งเตือน PadRemote เป็นอนุญาตในการตั้งค่าการแจ้งเตือน");
    row("sc_loading_title", "상태를 읽는 중이에요", "Reading status", "正在读取状态", "状態を読み込み中です", "Чтение состояния", "กำลังอ่านสถานะ");
    row("sc_loading_msg", "잠시 후 항목을 다시 눌러 확인하세요.", "Tap the item again in a moment to check.", "请稍后再次点按项目进行检查。", "少し待ってから項目をもう一度タップして確認してください。", "Через мгновение нажмите на пункт снова.", "แตะรายการอีกครั้งในอีกสักครู่เพื่อตรวจสอบ");
    row("sc_notif_ready_title", "알림 권한 허용됨", "Notification permission allowed", "通知权限已允许", "通知の権限は許可済み", "Разрешение на уведомления есть", "อนุญาตสิทธิ์การแจ้งเตือนแล้ว");
    row("sc_notif_ready_msg_pre33", "알림이 켜져 있어요. 감시 알림과 결과 알림을 표시할 수 있어요.", "Notifications are on. Watcher and result notifications can be shown.", "通知已开启，可以显示监视和结果通知。", "通知がオンです。監視通知と結果通知を表示できます。", "Уведомления включены. Можно показывать уведомления наблюдения и результата.", "การแจ้งเตือนเปิดอยู่ สามารถแสดงการแจ้งเตือนตัวเฝ้าดูและผลลัพธ์ได้");
    row("sc_notif_ready_msg", "알림 권한이 허용되어 있어요. 감시 알림과 결과 알림을 표시할 수 있어요.", "Notification permission is allowed. Watcher and result notifications can be shown.", "通知权限已允许，可以显示监视和结果通知。", "通知の権限が許可されています。監視通知と結果通知を表示できます。", "Разрешение на уведомления предоставлено. Можно показывать уведомления наблюдения и результата.", "ได้รับอนุญาตสิทธิ์การแจ้งเตือนแล้ว สามารถแสดงการแจ้งเตือนตัวเฝ้าดูและผลลัพธ์ได้");
    row("sc_notif_request_msg", "알림 권한 요청 창에서 [허용]을 눌러 주세요.", "Tap [Allow] in the notification permission dialog.", "请在通知权限请求窗口中点按[允许]。", "通知権限のリクエスト画面で [許可] を押してください。", "Нажмите [Разрешить] в окне запроса разрешения на уведомления.", "กด [อนุญาต] ในหน้าต่างขอสิทธิ์การแจ้งเตือน");
    row("sc_google_missing_title", "Google 앱이 설치되어 있지 않아요", "Google app is not installed", "未安装 Google 应用", "Google アプリがインストールされていません", "Приложение Google не установлено", "ยังไม่ได้ติดตั้งแอป Google");
    row("sc_google_missing_msg", "com.google.android.googlequicksearchbox 패키지가 필요해요. Play 스토어에서 Google 앱을 설치하세요.", "The com.google.android.googlequicksearchbox package is required. Install Google app from Play Store.", "需要 com.google.android.googlequicksearchbox 软件包。请从 Play 商店安装 Google 应用。", "com.google.android.googlequicksearchbox パッケージが必要です。Play ストアから Google アプリをインストールしてください。", "Требуется пакет com.google.android.googlequicksearchbox. Установите приложение Google из Play Store.", "ต้องมีแพ็กเกจ com.google.android.googlequicksearchbox ติดตั้งแอป Google จาก Play Store");
    row("sc_google_disabled_title", "Google 앱이 사용 중지되어 있어요", "Google app is disabled", "Google 应用已停用", "Google アプリが無効になっています", "Приложение Google отключено", "แอป Google ถูกปิดใช้งานอยู่");
    row("sc_google_disabled_msg", "SETUP의 [Google 앱 사용 설정]을 누르세요.", "Tap [Enable Google app] in SETUP.", "请点按 SETUP 中的[启用 Google 应用]。", "SETUP の [Google アプリを有効にする] を押してください。", "Нажмите [Включить приложение Google] в SETUP.", "กด [เปิดใช้งานแอป Google] ใน SETUP");
    row("sc_google_ok_title", "Google 앱 사용 중", "Google app enabled", "Google 应用使用中", "Google アプリ使用中", "Приложение Google включено", "กำลังใช้แอป Google");
    row("sc_google_ok_msg", "서클 투 서치·제미나이가 Google 앱을 통해 호출돼요.", "Circle to Search and Gemini are launched through the Google app.", "即圈即搜和 Gemini 通过 Google 应用调用。", "かこって検索と Gemini は Google アプリを通じて呼び出されます。", "Поиск по обводке и Gemini запускаются через приложение Google.", "Circle to Search และ Gemini ถูกเรียกผ่านแอป Google");
    row("sc_assist_google_title", "기본 어시스턴트: Google", "Default assistant: Google", "默认助理：Google", "デフォルトのアシスタント: Google", "Ассистент по умолчанию: Google", "ผู้ช่วยเริ่มต้น: Google");
    row("sc_assist_google_msg", "Google이 기본 디지털 어시스턴트로 지정되어 있어요.", "Google is set as the default digital assistant.", "Google 已设为默认数字助理。", "Google がデフォルトのデジタルアシスタントに設定されています。", "Google назначен ассистентом по умолчанию.", "Google ถูกตั้งเป็นผู้ช่วยดิจิทัลเริ่มต้นแล้ว");
    row("sc_assist_unset_title", "기본 어시스턴트가 미설정이에요", "Default assistant is not set", "未设置默认助理", "デフォルトのアシスタントが未設定です", "Ассистент по умолчанию не задан", "ยังไม่ได้ตั้งค่าผู้ช่วยเริ่มต้น");
    row("sc_assist_other_title", "다른 앱이 기본 어시스턴트예요", "Another app is the default assistant", "其他应用是默认助理", "他のアプリがデフォルトのアシスタントです", "Другое приложение — ассистент по умолчанию", "แอปอื่นเป็นผู้ช่วยเริ่มต้นอยู่");
    row("sc_assist_need_google_msg", "SETUP의 [Google 기본 어시스턴트로 설정]을 누르세요.", "Tap [Set Google as default assistant] in SETUP.", "请点按 SETUP 中的[设为默认 Google 助理]。", "SETUP の [Google をデフォルトのアシスタントに設定] を押してください。", "Нажмите [Назначить Google ассистентом] в SETUP.", "กด [ตั้ง Google เป็นผู้ช่วยเริ่มต้น] ใน SETUP");
    row("sc_screen_on_title", "화면 읽기 켜짐", "Screen reading on", "屏幕读取已开启", "画面読み取りオン", "Чтение экрана включено", "การอ่านหน้าจอเปิดอยู่");
    row("sc_screen_on_msg", "Assistant can see the screen(화면 텍스트·스크린샷)이 켜져 있어요.", "Assistant can see the screen (screen text and screenshots) is on.", "已开启 Assistant can see the screen（屏幕文字与截图）。", "Assistant can see the screen（画面テキスト・スクリーンショット）がオンです。", "Параметр Assistant can see the screen (текст экрана и снимки) включён.", "Assistant can see the screen (ข้อความหน้าจอและภาพหน้าจอ) เปิดอยู่");
    row("sc_screen_off_title", "화면 읽기가 꺼져 있어요", "Screen reading is off", "屏幕读取已关闭", "画面読み取りがオフです", "Чтение экрана отключено", "การอ่านหน้าจอปิดอยู่");
    row("sc_screen_off_msg", "SETUP의 [화면 읽기 켜기 (Assistant can see the screen)]를 누르세요.", "Tap [Turn on screen reading (Assistant can see the screen)] in SETUP.", "请点按 SETUP 中的[开启屏幕读取（Assistant can see the screen）]。", "SETUP の [画面読み取りをオン (Assistant can see the screen)] を押してください。", "Нажмите [Включить чтение экрана (Assistant can see the screen)] в SETUP.", "กด [เปิดการอ่านหน้าจอ (Assistant can see the screen)] ใน SETUP");
    row("sc_breeno_absent_title", "Breeno 앱이 없어요", "Breeno app is not present", "没有 Breeno 应用", "Breeno アプリがありません", "Приложение Breeno отсутствует", "ไม่มีแอป Breeno");
    row("sc_breeno_absent_msg", "하단 바 감지는 불가능하고 전원 버튼 길게 누르기 감지만 동작해요.", "Bottom-bar detection is unavailable; only power-button long-press detection works.", "无法检测底部导航栏，仅长按电源键的检测可用。", "下部バーの検知は不可で、電源ボタン長押しの検知のみ動作します。", "Обнаружение нижней панели недоступно; работает только долгое нажатие кнопки питания.", "ตรวจสอบแถบด้านล่างไม่ได้ ใช้งานได้เฉพาะการตรวจจับการกดปุ่มเปิดปิดค้าง");
    row("sc_breeno_disabled_title", "Breeno 비활성 (원하는 상태)", "Breeno disabled (desired)", "Breeno 已停用（理想状态）", "Breeno 無効（望ましい状態）", "Breeno отключён (как нужно)", "ปิดใช้งาน Breeno (ตามที่ต้องการ)");
    row("sc_breeno_disabled_msg", "하단 바 길게 누르기 감지가 동작할 수 있어요.", "Bottom-bar long-press detection can work.", "长按底部导航栏的检测可以工作。", "下部バー長押しの検知が動作できます。", "Обнаружение долгого нажатия нижней панели может работать.", "การตรวจจับการกดแถบด้านล่างค้างทำงานได้");
    row("sc_breeno_enabled_title", "Breeno가 활성 상태예요", "Breeno is enabled", "Breeno 处于启用状态", "Breeno が有効です", "Breeno включён", "Breeno เปิดใช้งานอยู่");
    row("sc_breeno_enabled_msg", "하단 바 감지를 쓰려면 SETUP의 [Breeno 비활성화]를 누르세요. 전원 버튼 감지는 Breeno 상태와 무관해요.", "To use bottom-bar detection, tap [Disable Breeno] in SETUP. Power-button detection works regardless of Breeno.", "要使用底部导航栏检测，请点按 SETUP 中的[停用 Breeno]。电源键检测与 Breeno 状态无关。", "下部バー検知を使うには SETUP の [Breeno を無効にする] を押してください。電源ボタン検知は Breeno の状態と無関係です。", "Чтобы использовать обнаружение нижней панели, нажмите [Отключить Breeno] в SETUP. Долгое нажатие кнопки питания не зависит от Breeno.", "หากต้องการใช้การตรวจสอบแถบด้านล่าง ให้กด [ปิดใช้งาน Breeno] ใน SETUP การตรวจจับปุ่มเปิดปิดไม่ขึ้นกับสถานะ Breeno");
    row("sc_market_absent_title", "HeyTap 앱스토어가 없어요", "HeyTap App Market is not present", "没有 HeyTap 应用商店", "HeyTap アプリストアがありません", "HeyTap App Market отсутствует", "ไม่มี HeyTap App Market");
    row("sc_market_absent_msg", "Google 앱을 다시 끄는 감시 대상이 없어요.", "There is nothing for it to disable again.", "没有会再次停用 Google 应用的对象。", "Google アプリを再び無効にする監視対象がありません。", "Некому снова отключать приложение Google.", "ไม่มีเป้าหมายที่จะปิดใช้งานแอป Google อีก");
    row("sc_market_ok_title", "HeyTap 앱스토어 활성", "HeyTap App Market active", "HeyTap 应用商店已启用", "HeyTap アプリストア有効", "HeyTap App Market активен", "HeyTap App Market ใช้งานอยู่");
    row("sc_market_ok_msg", "Google 앱을 비활성화하지 않았는지 읽기 전용으로 점검해요.", "Read-only check that it has not disabled the Google app.", "以只读方式检查是否停用了 Google 应用。", "Google アプリを無効にしていないかを読み取り専用で確認します。", "Проверка только на чтение: не отключён ли Google.", "ตรวจสอบแบบอ่านอย่างเดียวว่าไม่ได้ปิดใช้งานแอป Google");
    row("sc_market_disabled_title", "HeyTap 앱스토어가 비활성 상태예요", "HeyTap App Market is disabled", "HeyTap 应用商店已停用", "HeyTap アプリストアが無効です", "HeyTap App Market отключён", "HeyTap App Market ถูกปิดใช้งานอยู่");
    row("sc_market_disabled_msg", "Google 앱을 다시 켜 두세요. 필요하면 앱 설정 화면에서 HeyTap 앱스토어를 사용으로 바꿀 수 있어요.", "Enable the Google app again. If needed, enable HeyTap App Market in its app settings screen.", "请重新启用 Google 应用。如有需要，可在应用设置中将 HeyTap 应用商店改为启用。", "Google アプリを再度オンにしてください。必要ならアプリ設定画面で HeyTap アプリストアを使用可にできます。", "Снова включите приложение Google. При необходимости включите HeyTap App Market в настройках приложения.", "เปิดใช้งานแอป Google อีกครั้ง หากจำเป็นสามารถเปิด HeyTap App Market ในการตั้งค่าแอปได้");
    row("sc_watch_on_title", "Breeno 로그 감시 실행 중", "Breeno log watcher running", "Breeno 日志监视运行中", "Breeno ログ監視を実行中", "Наблюдение за журналом Breeno работает", "ตัวเฝ้าดูบันทึก Breeno กำลังทำงาน");
    row("sc_watch_on_msg", "알림의 [끄기] 또는 TRIGGERS 버튼으로 한 번에 끌 수 있어요.", "Turn it off at once with [Stop] in the notification or the TRIGGERS button.", "可通过通知中的[停止]或 TRIGGERS 按钮一次关闭。", "通知の [停止] または TRIGGERS のボタンで一気にオフにできます。", "Отключите сразу кнопкой [Выкл.] в уведомлении или кнопкой в TRIGGERS.", "ปิดได้ทันทีด้วย [ปิด] ในการแจ้งเตือนหรือปุ่มใน TRIGGERS");
    row("sc_watch_on_no_notif_msg", "감시는 실행 중이지만 알림 권한이 꺼져 있어 상태 알림과 [끄기] 버튼이 보이지 않아요. TRIGGERS의 [Breeno 로그 감시 끄기] 버튼으로 끌 수 있어요.", "The watcher is running, but notifications are off, so the status notification and its [Stop] button are hidden. Turn it off with [Turn off Breeno log watcher] in TRIGGERS.", "监视正在运行，但通知权限已关闭，状态通知和[停止]按钮不会显示。可在 TRIGGERS 中点按[关闭 Breeno 日志监视]来关闭。", "監視は実行中ですが通知がオフのため、状態通知と [停止] ボタンは表示されません。TRIGGERS の [Breeno ログ監視をオフ] でオフにできます。", "Наблюдение работает, но уведомления отключены, поэтому статусное уведомление и кнопка [Выкл.] не показываются. Отключите кнопкой [Отключить наблюдение за журналом Breeno] в TRIGGERS.", "ตัวเฝ้าดูกำลังทำงาน แต่การแจ้งเตือนปิดอยู่ การแจ้งเตือนสถานะและปุ่ม [ปิด] จึงไม่แสดง ปิดได้ด้วยปุ่ม [ปิดตัวเฝ้าดูบันทึก Breeno] ใน TRIGGERS");
    row("sc_watch_off_title", "Breeno 로그 감시가 꺼져 있어요", "Breeno log watcher is off", "Breeno 日志监视已关闭", "Breeno ログ監視がオフです", "Наблюдение за журналом Breeno отключено", "ตัวเฝ้าดูบันทึก Breeno ปิดอยู่");
    row("sc_watch_off_msg", "TRIGGERS의 [Breeno 로그 감시 켜기]를 누르면 하단 바·전원 버튼 길게 누르기를 감지해요.", "Tap [Turn on Breeno log watcher] in TRIGGERS to detect bottom-bar and power-button long presses.", "点按 TRIGGERS 中的[开启 Breeno 日志监视]即可检测长按底部导航栏和电源键。", "TRIGGERS の [Breeno ログ監視をオン] を押すと、下部バー・電源ボタンの長押しを検知します。", "Нажмите [Включить наблюдение за журналом Breeno] в TRIGGERS, чтобы обнаруживать долгие нажатия нижней панели и кнопки питания.", "กด [เปิดตัวเฝ้าดูบันทึก Breeno] ใน TRIGGERS เพื่อตรวจจับการกดแถบด้านล่างและปุ่มเปิดปิดค้าง");
    row("sc_warm_ready_title", "빠른 호출: 대기 중", "Fast call: standby", "快速调用：待机中", "高速呼び出し: 待機中", "Быстрый вызов: в ожидании", "การเรียกเร็ว: รอพร้อม");
    row("sc_warm_ready_msg", "상주 워밍업 헬퍼가 바인더를 잡아 두어 감지 즉시 파이프 한 줄로 호출해요.", "The resident warm-up helper holds the binder, so one pipe line launches immediately upon detection.", "常驻预热助手已持有 binder，检测到时可立即通过一行管道调用。", "常駐ウォームアップヘルパーがバインダーを保持し、検知と同時にパイプ1行で呼び出します。", "Постоянный прогретый помощник держит binder и запускает вызов одной строкой в канал сразу после обнаружения.", "ตัวช่วยอุ่นเครื่องที่ทำงานอยู่ถือ binder ไว้ จึงเรียกได้ทันทีด้วยข้อความเดียวในไปป์เมื่อตรวจพบ");
    row("sc_warm_loading_title", "빠른 호출 상태를 읽는 중이에요", "Reading fast-call status", "正在读取快速调用状态", "高速呼び出しの状態を読み込み中です", "Чтение состояния быстрого вызова", "กำลังอ่านสถานะการเรียกเร็ว");
    row("sc_warm_off_title", "빠른 호출: 꺼짐", "Fast call: off", "快速调用：关闭", "高速呼び出し: オフ", "Быстрый вызов: выкл.", "การเรียกเร็ว: ปิด");
    row("sc_warm_orphan_msg", "상주 헬퍼 PID가 남아 있지만 이 앱이 연결하고 있지 않아요. 감시를 껐다 켜면 정리돼요.", "A resident helper PID remains, but this app is not connected to it. Turn the watcher off and on to clean it up.", "残留了常驻助手 PID，但本应用未连接。关闭再开启监视即可清理。", "常駐ヘルパーの PID が残っていますが、このアプリは接続していません。監視をオフにしてオンにすると整理されます。", "Остался PID постоянного помощника, но приложение к нему не подключено. Выключите и снова включите наблюдение, чтобы очистить.", "ยังมี PID ของตัวช่วยที่ทำงานอยู่ แต่แอปนี้ไม่ได้เชื่อมต่อ ปิดแล้วเปิดตัวเฝ้าดูอีกครั้งเพื่อล้าง");
    row("sc_warm_off_msg", "Breeno 로그 감시를 켜면 상주 헬퍼가 함께 대기해요. 감시 없이 원탭·타일은 원샷 호출로 동작해요.", "Turning on the Breeno log watcher starts the resident helper in standby. Without it, one-tap and tiles use a one-shot call.", "开启 Breeno 日志监视时，常驻助手会一起待机。没有监视时，一键和磁贴使用单次调用。", "Breeno ログ監視をオンにすると常駐ヘルパーも待機します。監視なしのワンタップ・タイルはワンショット呼び出しで動作します。", "При включении наблюдения за журналом Breeno постоянный помощник тоже переходит в ожидание. Без наблюдения кнопки и плитки используют одиночный вызов.", "เมื่อเปิดตัวเฝ้าดูบันทึก Breeno ตัวช่วยที่ทำงานอยู่จะรอพร้อมด้วย หากไม่เปิดตัวเฝ้าดู ปุ่มแตะครั้งเดียวและไทล์จะเรียกแบบครั้งเดียว");
    row("badge_ready", "{1}/{2} 준비됨", "{1}/{2} ready", "{1}/{2} 已就绪", "{1}/{2} 準備完了", "{1}/{2} готово", "พร้อม {1}/{2}");

    // ---- SETUP card ----
    row("setup_title", "원클릭 설정 & 순정 복구", "One-tap setup & restore stock", "一键设置与恢复原厂", "ワンクリック設定と純正復元", "Настройка в один клик и восстановление", "ตั้งค่าในคลิกเดียวและคืนค่าต้นฉบับ");
    row("setup_summary", "바꾸기 전에 현재 값을 /data/adb/padremote/backup.env에 저장하고, [순정 복구]로 그대로 되돌려요.", "Current values are saved to /data/adb/padremote/backup.env before any change, and [Restore stock] puts them back exactly.", "更改前会把当前值保存到 /data/adb/padremote/backup.env，[恢复原厂] 可原样还原。", "変更前に現在の値を /data/adb/padremote/backup.env に保存し、[純正に復元] でそのまま戻します。", "Перед изменением текущие значения сохраняются в /data/adb/padremote/backup.env, а [Восстановить заводские] возвращает их как было.", "ก่อนเปลี่ยนแปลงจะบันทึกค่าปัจจุบันไว้ที่ /data/adb/padremote/backup.env และ [คืนค่าต้นฉบับ] จะคืนค่าให้เหมือนเดิม");
    row("done_title", "완료", "Done", "完成", "完了", "Готово", "เสร็จสิ้น");
    row("problem_title", "문제가 생겼어요", "Something went wrong", "出了问题", "問題が発生しました", "Возникла проблема", "เกิดปัญหา");
    row("setup_assistant_done", "✓ Google이 기본 어시스턴트", "✓ Google is the default assistant", "✓ Google 是默认助理", "✓ Google がデフォルトのアシスタント", "✓ Google — ассистент по умолчанию", "✓ Google เป็นผู้ช่วยเริ่มต้น");
    row("setup_assistant_btn", "Google 기본 어시스턴트로 설정", "Set Google as default assistant", "设为默认 Google 助理", "Google をデフォルトのアシスタントに設定", "Назначить Google ассистентом", "ตั้ง Google เป็นผู้ช่วยเริ่มต้น");
    row("setup_assistant_busy", "Google 기본 어시스턴트로 설정 중…", "Setting Google as default assistant…", "正在设为默认 Google 助理…", "Google をデフォルトのアシスタントに設定中…", "Назначение Google ассистентом…", "กำลังตั้ง Google เป็นผู้ช่วยเริ่มต้น…");
    row("setup_assistant_need_google", "Google 앱을 먼저 설치·사용 설정해야 어시스턴트로 지정할 수 있어요.", "Install and enable the Google app first to set it as the assistant.", "请先安装并启用 Google 应用，才能设为助理。", "アシスタントに指定するには、先に Google アプリをインストールして有効にしてください。", "Сначала установите и включите приложение Google, чтобы назначить его ассистентом.", "ติดตั้งและเปิดใช้งานแอป Google ก่อนจึงจะตั้งเป็นผู้ช่วยได้");
    row("setup_screen_off_btn", "화면 읽기 끄기", "Turn off screen reading", "关闭屏幕读取", "画面読み取りをオフ", "Отключить чтение экрана", "ปิดการอ่านหน้าจอ");
    row("setup_screen_on_btn", "화면 읽기 켜기 (Assistant can see the screen)", "Turn on screen reading (Assistant can see the screen)", "开启屏幕读取（Assistant can see the screen）", "画面読み取りをオン (Assistant can see the screen)", "Включить чтение экрана (Assistant can see the screen)", "เปิดการอ่านหน้าจอ (Assistant can see the screen)");
    row("setup_screen_off_busy", "화면 읽기 끄는 중…", "Turning off screen reading…", "正在关闭屏幕读取…", "画面読み取りをオフにしています…", "Отключение чтения экрана…", "กำลังปิดการอ่านหน้าจอ…");
    row("setup_screen_on_busy", "화면 읽기 켜는 중…", "Turning on screen reading…", "正在开启屏幕读取…", "画面読み取りをオンにしています…", "Включение чтения экрана…", "กำลังเปิดการอ่านหน้าจอ…");
    row("setup_google_enable_btn", "Google 앱 사용 설정", "Enable Google app", "启用 Google 应用", "Google アプリを有効にする", "Включить приложение Google", "เปิดใช้งานแอป Google");
    row("setup_google_enable_busy", "Google 앱 사용 설정 중…", "Enabling Google app…", "正在启用 Google 应用…", "Google アプリを有効にしています…", "Включение приложения Google…", "กำลังเปิดใช้งานแอป Google…");
    row("setup_breeno_enable_btn", "Breeno 다시 활성화", "Re-enable Breeno", "重新启用 Breeno", "Breeno を再度有効にする", "Снова включить Breeno", "เปิดใช้งาน Breeno อีกครั้ง");
    row("setup_breeno_disable_btn", "Breeno 비활성화", "Disable Breeno", "停用 Breeno", "Breeno を無効にする", "Отключить Breeno", "ปิดใช้งาน Breeno");
    row("setup_breeno_enable_busy", "Breeno 다시 활성화 중…", "Re-enabling Breeno…", "正在重新启用 Breeno…", "Breeno を再度有効にしています…", "Повторное включение Breeno…", "กำลังเปิดใช้งาน Breeno อีกครั้ง…");
    row("setup_breeno_disable_busy", "Breeno 비활성화 중…", "Disabling Breeno…", "正在停用 Breeno…", "Breeno を無効にしています…", "Отключение Breeno…", "กำลังปิดใช้งาน Breeno…");
    row("setup_breeno_absent_caption", "Breeno 앱(com.heytap.speechassist)이 없어 비활성화할 대상이 없어요. 삭제된 경우 하단 바 감지는 동작하지 않아요.", "The Breeno app (com.heytap.speechassist) is missing, so there is nothing to disable. If it was removed, bottom-bar detection will not work.", "没有 Breeno 应用（com.heytap.speechassist），无需停用。若已被删除，底部导航栏检测将无法工作。", "Breeno アプリ (com.heytap.speechassist) がないため無効にする対象がありません。削除されている場合、下部バー検知は動作しません。", "Приложение Breeno (com.heytap.speechassist) отсутствует, отключать нечего. Если оно удалено, обнаружение нижней панели не работает.", "ไม่มีแอป Breeno (com.heytap.speechassist) จึงไม่มีอะไรให้ปิดใช้งาน หากถูกลบ การตรวจสอบแถบด้านล่างจะไม่ทำงาน");
    row("setup_restore_btn", "순정 복구 (저장된 초기값으로 되돌리기)", "Restore stock (back to saved original values)", "恢复原厂（还原为保存的初始值）", "純正に復元（保存した初期値に戻す）", "Восстановить заводские (вернуть сохранённые значения)", "คืนค่าต้นฉบับ (กลับเป็นค่าเริ่มต้นที่บันทึกไว้)");
    row("setup_restore_busy", "순정 복구 중…", "Restoring stock…", "正在恢复原厂…", "純正に復元中…", "Восстановление заводских…", "กำลังคืนค่าต้นฉบับ…");
    row("setup_backup_present", "backup.env가 있어요. 어시스턴트·화면 읽기·Breeno 상태를 저장해 둔 값으로 되돌려요.", "backup.env exists. It restores the assistant, screen reading and Breeno state to the saved values.", "存在 backup.env，可将助理、屏幕读取和 Breeno 状态还原为保存的值。", "backup.env があります。アシスタント・画面読み取り・Breeno の状態を保存した値に戻します。", "Есть backup.env: ассистент, чтение экрана и Breeno вернутся к сохранённым значениям.", "มี backup.env จะคืนค่าผู้ช่วย การอ่านหน้าจอ และสถานะ Breeno กลับเป็นค่าที่บันทึกไว้");
    row("setup_backup_absent", "아직 저장된 초기값이 없어요. 위 설정을 바꾸면 자동으로 backup.env를 만들어요.", "No stock values saved yet. Changing a setting above creates backup.env automatically.", "尚未保存初始值。更改上方设置时会自动创建 backup.env。", "まだ保存された初期値はありません。上の設定を変更すると自動で backup.env を作ります。", "Сохранённых значений ещё нет. Изменение настройки выше автоматически создаст backup.env.", "ยังไม่มีค่าเริ่มต้นที่บันทึกไว้ การเปลี่ยนการตั้งค่าด้านบนจะสร้าง backup.env โดยอัตโนมัติ");

    // ---- TRIGGERS card ----
    row("triggers_title", "원탭 실행 · 빠른 설정 타일", "One-tap launch · Quick Settings tiles", "一键启动 · 快捷设置磁贴", "ワンタップ実行・クイック設定タイル", "Запуск в одно касание · Плитки", "เรียกใช้แตะครั้งเดียว · ไทล์การตั้งค่าด่วน");
    row("triggers_summary", "su로 직접 호출하고, 거부되면 Google 핸드오프 → ASSIST → 검색 순서로 자동 대체해요.", "Calls directly through su; if refused, falls back in order: Google handoff → ASSIST → search.", "通过 su 直接调用；若被拒绝，会按 Google 交接 → ASSIST → 搜索的顺序自动替代。", "su で直接呼び出し、拒否されたら Google ハンドオフ → ASSIST → 検索の順に自動で代替します。", "Вызов напрямую через su; при отказе автоматически перебирает: Google handoff → ASSIST → поиск.", "เรียกผ่าน su โดยตรง หากถูกปฏิเสธจะลองใหม่ตามลำดับ Google handoff → ASSIST → ค้นหา");
    row("trigger_running", "{1} 실행 중…", "Running {1}…", "正在运行 {1}…", "{1} を実行中…", "Выполняется: {1}…", "กำลังทำงาน {1}…");
    row("trigger_result_title", "호출 결과", "Call result", "调用结果", "呼び出し結果", "Результат вызова", "ผลการเรียก");
    row("trigger_fail_title", "호출 실패", "Call failed", "调用失败", "呼び出し失敗", "Вызов не удался", "การเรียกไม่สำเร็จ");
    row("last_trigger_caption", "마지막 실행: {1}", "Last run: {1}", "上次运行：{1}", "最後の実行: {1}", "Последний запуск: {1}", "ล่าสุด: {1}");
    row("test_cts_btn", "서클 투 서치 테스트", "Test Circle to Search", "测试即圈即搜", "かこって検索をテスト", "Тест поиска по обводке", "ทดสอบ Circle to Search");
    row("test_gemini_btn", "제미나이 테스트", "Test Gemini", "测试 Gemini", "Gemini をテスト", "Тест Gemini", "ทดสอบ Gemini");
    row("trigger_need_root", "임시 루팅(su)을 허용하면 테스트할 수 있어요.", "Allow temporary root (su) to test.", "允许临时 root（su）后即可测试。", "一時 root（su）を許可するとテストできます。", "Разрешите временный root (su), чтобы протестировать.", "อนุญาต root ชั่วคราว (su) เพื่อทดสอบ");
    row("trigger_need_google", "Google 앱을 사용 설정해야 실행할 수 있어요.", "Enable the Google app to run.", "需要启用 Google 应用才能运行。", "実行するには Google アプリを有効にしてください。", "Включите приложение Google, чтобы запускать.", "ต้องเปิดใช้งานแอป Google จึงจะทำงานได้");
    row("trigger_hint", "화면이 켜져 있고 잠금이 해제된 상태에서 실행하세요. 결과는 '요청 전달됨'이며 실제 화면 표시는 기기에서 확인해야 해요.", "Run with the screen on and unlocked. The result means 'request delivered'; confirm the actual screen on the device.", "请在屏幕开启且已解锁时运行。结果表示“请求已送达”，实际画面需在设备上确认。", "画面がオンでロック解除された状態で実行してください。結果は「リクエスト送信済み」で、実際の画面表示は端末で確認が必要です。", "Запускайте при включённом и разблокированном экране. Результат означает «запрос отправлен»; фактический экран проверьте на устройстве.", "เรียกใช้ขณะหน้าจอเปิดและปลดล็อกแล้ว ผลลัพธ์หมายถึง 'ส่งคำขอแล้ว' ต้องตรวจสอบการแสดงผลจริงบนอุปกรณ์");
    row("tile_add_heading", "빠른 설정 타일 추가", "Add Quick Settings tiles", "添加快捷设置磁贴", "クイック設定タイルを追加", "Добавить плитки быстрых настроек", "เพิ่มไทล์การตั้งค่าด่วน");
    row("tile_add_body", "알림 패널을 내리고 편집(연필) → '서클 투 서치 (CTS)'와 '제미나이' 타일을 끌어다 놓으세요. 타일을 누르면 알림 패널이 접힌 뒤 실행돼요.", "Open the notification shade → Edit (pencil) → drag in the 'Circle to Search (CTS)' and 'Gemini' tiles. Tapping a tile collapses the shade first, then runs.", "下拉通知栏 → 编辑（铅笔）→ 将“即圈即搜 (CTS)”和“Gemini”磁贴拖入。点按磁贴会先收起通知栏再运行。", "通知パネルを開き、編集（鉛筆）→「かこって検索 (CTS)」と「Gemini」タイルをドラッグして追加。タイルをタップすると通知パネルが閉じてから実行されます。", "Откройте панель уведомлений → Изменить (карандаш) → перетащите плитки «Поиск по обводке (CTS)» и «Gemini». При нажатии панель сначала сворачивается, затем запускается вызов.", "เปิดแผงการแจ้งเตือน → แก้ไข (ดินสอ) → ลากไทล์ 'Circle to Search (CTS)' และ 'Gemini' มาใส่ เมื่อแตะไทล์ แผงจะยุบก่อนแล้วจึงทำงาน");
    row("tile_add_caption", "타일은 알림 패널을 내리는 시스템 동작(startActivityAndCollapse)을 거쳐 잠금 화면에서는 해제를 먼저 요청해요.", "Tiles use the system call that collapses the shade (startActivityAndCollapse) and ask for unlock first on the lock screen.", "磁贴通过收起通知栏的系统调用（startActivityAndCollapse）运行，锁屏时会先请求解锁。", "タイルは通知パネルを閉じるシステム動作 (startActivityAndCollapse) を経由し、ロック画面では先にロック解除を要求します。", "Плитки используют системный вызов сворачивания панели (startActivityAndCollapse), а на экране блокировки сначала просят разблокировать.", "ไทล์ใช้การยุบแผงของระบบ (startActivityAndCollapse) และบนหน้าจอล็อกจะขอบปลดล็อกก่อน");
    row("watch_heading", "Breeno 로그 감시 (선택 · 기본 꺼짐)", "Breeno log watcher (optional, off by default)", "Breeno 日志监视（可选 · 默认关闭）", "Breeno ログ監視（任意・既定はオフ）", "Наблюдение за журналом Breeno (необязательно, по умолчанию выкл.)", "ตัวเฝ้าดูบันทึก Breeno (ไม่บังคับ · ปิดโดยค่าเริ่มต้น)");
    row("watch_body", "su로 `logcat -b system`을 읽어 하단 바 길게 누르기(Breeno 비활성 상태)와 전원 버튼 길게 누르기를 감지하면 각각 서클 투 서치와 제미나이를 실행해요. ADB READ_LOGS 재승인도, system_server 훅도 없어요.", "Reads `logcat -b system` via su; a bottom-bar long press (with Breeno disabled) runs Circle to Search and a power-button long press runs Gemini. No ADB READ_LOGS re-grant, no system_server hook.", "通过 su 读取 `logcat -b system`，检测到长按底部导航栏（Breeno 已停用）和长按电源键时，分别运行即圈即搜和 Gemini。无需重新授予 ADB READ_LOGS，也没有 system_server 钩子。", "su で `logcat -b system` を読み、下部バー長押し（Breeno 無効時）と電源ボタン長押しを検知すると、それぞれかこって検索と Gemini を実行します。ADB READ_LOGS の再許可も system_server フックもありません。", "Читает `logcat -b system` через su: долгое нажатие нижней панели (при отключённом Breeno) запускает поиск по обводке, долгое нажатие кнопки питания — Gemini. Без повторного разрешения ADB READ_LOGS и без хука system_server.", "อ่าน `logcat -b system` ด้วย su เมื่อตรวจพบการกดแถบด้านล่างค้าง (เมื่อ Breeno ปิดใช้งาน) และการกดปุ่มเปิดปิดค้าง จะเรียก Circle to Search และ Gemini ตามลำดับ ไม่ต้องอนุมัติ ADB READ_LOGS ซ้ำ และไม่มีฮุก system_server");
    row("watch_breeno_active_title", "하단 바 감지는 Breeno가 비활성일 때만 동작해요", "Bottom-bar detection works only while Breeno is disabled", "底部导航栏检测仅在 Breeno 停用时有效", "下部バー検知は Breeno が無効なときだけ動作します", "Обнаружение нижней панели работает только при отключённом Breeno", "การตรวจสอบแถบด้านล่างทำงานเฉพาะเมื่อ Breeno ถูกปิดใช้งาน");
    row("watch_breeno_active_body", "Breeno가 활성 상태면 실패 로그가 남지 않아요. 전원 버튼 길게 누르기 감지는 Breeno 상태와 무관하게 동작합니다. [Breeno 비활성화]를 누른 뒤 감시를 켜세요.", "While Breeno is enabled, no failure log is written. Power-button detection works regardless of Breeno. Tap [Disable Breeno], then turn on the watcher.", "Breeno 启用时不会留下失败日志。长按电源键的检测与 Breeno 状态无关。请先点按[停用 Breeno]，再开启监视。", "Breeno が有効な間は失敗ログが残りません。電源ボタン長押し検知は Breeno の状態と無関係に動作します。[Breeno を無効にする] を押してから監視をオンにしてください。", "Пока Breeno включён, строки ошибки не появляются. Обнаружение кнопки питания работает независимо. Нажмите [Отключить Breeno] и включите наблюдение.", "เมื่อ Breeno เปิดใช้งานจะไม่มีบันทึกความล้มเหลว การตรวจจับปุ่มเปิดปิดค้างทำงานได้ไม่ขึ้นกับ Breeno กด [ปิดใช้งาน Breeno] แล้วเปิดตัวเฝ้าดู");
    row("watch_breeno_absent_title", "Breeno가 삭제되어 있어요", "Breeno has been removed", "Breeno 已被删除", "Breeno が削除されています", "Breeno удалён", "Breeno ถูกลบออกแล้ว");
    row("watch_breeno_absent_body", "하단 바 길게 누르기 감지는 불가능하고 전원 버튼 길게 누르기 감지만 동작해요.", "Bottom-bar long-press detection is unavailable; only power-button detection works.", "无法检测长按底部导航栏，仅长按电源键检测可用。", "下部バー長押し検知は不可で、電源ボタン長押し検知のみ動作します。", "Обнаружение долгого нажатия нижней панели недоступно; работает только кнопка питания.", "ตรวจสอบการกดแถบด้านล่างค้างไม่ได้ ใช้งานได้เฉพาะการตรวจจับปุ่มเปิดปิดค้าง");
    row("watch_running_title", "감시가 실행 중이에요", "Watcher is running", "监视正在运行", "監視を実行中です", "Наблюдение работает", "ตัวเฝ้าดูกำลังทำงาน");
    row("watch_running_body", "알림의 [끄기] 또는 아래 버튼으로 한 번에 끌 수 있어요.", "Turn it off at once with [Stop] in the notification or the button below.", "可通过通知中的[停止]或下方按钮一次关闭。", "通知の [停止] または下のボタンで一気にオフにできます。", "Отключите сразу кнопкой [Выкл.] в уведомлении или кнопкой ниже.", "ปิดได้ทันทีด้วย [ปิด] ในการแจ้งเตือนหรือปุ่มด้านล่าง");
    row("watch_running_no_notif_body", "알림 권한이 꺼져 있어 상태 알림과 [끄기] 버튼이 보이지 않아요. 아래 [Breeno 로그 감시 끄기] 버튼으로 끌 수 있어요.", "Notifications are off, so the status notification and its [Stop] button are hidden. Turn the watcher off with the button below.", "通知权限已关闭，状态通知和[停止]按钮不会显示。请用下方按钮关闭监视。", "通知がオフのため、状態通知と [停止] ボタンは表示されません。下のボタンでオフにできます。", "Уведомления отключены, поэтому статусное уведомление и кнопка [Выкл.] не показываются. Отключите наблюдение кнопкой ниже.", "การแจ้งเตือนปิดอยู่ การแจ้งเตือนสถานะและปุ่ม [ปิด] จึงไม่แสดง ปิดตัวเฝ้าดูได้ด้วยปุ่มด้านล่าง");
    row("watch_last_event_caption", "감시 기록: {1}", "Watcher log: {1}", "监视记录：{1}", "監視記録: {1}", "Журнал наблюдения: {1}", "บันทึกตัวเฝ้าดู: {1}");
    row("watch_stop_btn", "Breeno 로그 감시 끄기", "Turn off Breeno log watcher", "关闭 Breeno 日志监视", "Breeno ログ監視をオフ", "Отключить наблюдение за журналом Breeno", "ปิดตัวเฝ้าดูบันทึก Breeno");
    row("watch_start_btn", "Breeno 로그 감시 켜기", "Turn on Breeno log watcher", "开启 Breeno 日志监视", "Breeno ログ監視をオン", "Включить наблюдение за журналом Breeno", "เปิดตัวเฝ้าดูบันทึก Breeno");
    row("watch_caption", "감시는 화면이 켜져 있고 잠금이 해제됐을 때만 실행해요. 최근 앱 '모두 닫기'로 Google이 종료되면 첫 호출이 비어 보일 수 있어요.", "The watcher runs only while the screen is on and unlocked. If 'Close all' in recents stops Google, the first call may appear empty.", "监视仅在屏幕开启且已解锁时运行。若最近任务中的“全部关闭”结束了 Google，首次调用可能空白。", "監視は画面がオンでロック解除されているときだけ実行します。最近のアプリの「すべて閉じる」で Google が終了すると、最初の呼び出しが空に見えることがあります。", "Наблюдение работает только при включённом и разблокированном экране. Если «Закрыть все» в недавних приложениях остановит Google, первый вызов может быть пустым.", "ตัวเฝ้าดูทำงานเฉพาะเมื่อหน้าจอเปิดและปลดล็อกแล้ว หาก 'ปิดทั้งหมด' ในแอปล่าสุดทำให้ Google หยุดลง การเรียกครั้งแรกอาจว่างเปล่า");

    // ---- RECENTS card ----
    row("recents_title", "최근 앱에서 숨기기 (기본 꺼짐)", "Hide from recents (off by default)", "在最近任务中隐藏（默认关闭）", "最近のアプリから隠す（既定はオフ）", "Скрыть из недавних (по умолчанию выкл.)", "ซ่อนจากแอปล่าสุด (ปิดโดยค่าเริ่มต้น)");
    row("recents_row_label", "최근 앱 숨기기", "Hide from recents", "隐藏于最近任务", "最近のアプリから隠す", "Скрыть из недавних", "ซ่อนจากแอปล่าสุด");
    row("recents_apply_failed_title", "최근 앱 설정을 적용하지 못했어요", "Could not apply the recents setting", "无法应用最近任务设置", "最近のアプリ設定を適用できませんでした", "Не удалось применить настройку недавних", "ใช้การตั้งค่าแอปล่าสุดไม่สำเร็จ");
    row("recents_enable_btn", "최근 앱 숨기기 켜기", "Turn on hide from recents", "开启隐藏于最近任务", "最近のアプリから隠すをオン", "Включить скрытие из недавних", "เปิดการซ่อนจากแอปล่าสุด");
    row("recents_disable_btn", "최근 앱 숨기기 끄기", "Turn off hide from recents", "关闭隐藏于最近任务", "最近のアプリから隠すをオフ", "Отключить скрытие из недавних", "ปิดการซ่อนจากแอปล่าสุด");
    row("recents_body", "최근 앱(작업 전환) 화면에서 숨겨 실수로 밀어 끄는 걸 줄여 줍니다. 일부 기기는 백그라운드 유지를 위해 배터리 최적화 제외·자동 실행 허용을 함께 권장합니다.", "Hides this screen from recents (task switcher) to reduce accidental swipes. Some devices also recommend excluding it from battery optimization and allowing auto-start to stay alive in the background.", "在最近任务（任务切换）画面中隐藏，减少误滑关闭。部分设备还建议将应用排除在电池优化之外并允许自启动，以保持后台运行。", "最近のアプリ（タスク切り替え）画面から隠し、誤ってスワイプして閉じるのを減らします。一部の端末ではバックグラウンド維持のためバッテリー最適化の除外と自動起動の許可も推奨されます。", "Скрывает этот экран из недавних (переключателя задач), чтобы реже закрывать его случайным свайпом. На некоторых устройствах также советуют отключить оптимизацию батареи и разрешить автозапуск.", "ซ่อนหน้านี้จากแอปล่าสุด (ตัวสลับงาน) เพื่อลดการปัดปิดโดยไม่ตั้งใจ บางอุปกรณ์แนะนำให้ยกเว้นการประหยัดแบตเตอรี่และอนุญาตให้เริ่มอัตโนมัติเพื่อทำงานเบื้องหลัง");
    row("recents_caption", "켜면 이 화면(PadRemote)의 작업이 최근 앱 목록에서 빠지고, 끄면 다시 나타나요. 최근 앱 표시만 바꾸는 설정이며 백그라운드 종료를 막아 주지는 않아요.", "When on, this screen's (PadRemote) task disappears from recents and reappears when off. It only changes the recents display; it does not stop the background from being killed.", "开启后此画面（PadRemote）的任务会从最近任务列表中消失，关闭后重新出现。此项只改变最近任务显示，并不会阻止后台被结束。", "オンにするとこの画面 (PadRemote) のタスクが最近のアプリ一覧から消え、オフにすると再び表示されます。最近のアプリ表示だけを変える設定で、バックグラウンド終了を防ぐものではありません。", "Во включённом состоянии задача этого экрана (PadRemote) исчезает из недавних, а при выключении появляется снова. Настройка меняет только отображение в недавних и не защищает от завершения в фоне.", "เมื่อเปิด งานของหน้านี้ (PadRemote) จะหายจากรายการแอปล่าสุด และจะกลับมาเมื่อปิด เป็นการตั้งค่าการแสดงในแอปล่าสุดเท่านั้น ไม่ได้ป้องกันการถูกปิดในเบื้องหลัง");
    row("recents_task_not_found_apply", "이 화면의 작업을 찾지 못해 최근 앱 숨기기를 적용하지 못했어요.", "Could not find this screen's task, so hide from recents was not applied.", "找不到此画面的任务，无法应用隐藏于最近任务。", "この画面のタスクが見つからず、最近のアプリから隠すを適用できませんでした。", "Не удалось найти задачу этого экрана, поэтому скрытие из недавних не применено.", "ไม่พบงานของหน้านี้ จึงใช้การซ่อนจากแอปล่าสุดไม่ได้");
    row("recents_task_not_found_disable", "이 화면의 작업을 찾지 못해 최근 앱 숨기기를 해제하지 못했어요.", "Could not find this screen's task, so hide from recents was not turned off.", "找不到此画面的任务，无法关闭隐藏于最近任务。", "この画面のタスクが見つからず、最近のアプリから隠すを解除できませんでした。", "Не удалось найти задачу этого экрана, поэтому скрытие из недавних не отключено.", "ไม่พบงานของหน้านี้ จึงปิดการซ่อนจากแอปล่าสุดไม่ได้");
    row("recents_save_failed", "최근 앱 숨기기 설정을 저장하지 못했어요.", "Could not save the hide-from-recents setting.", "无法保存隐藏于最近任务设置。", "最近のアプリから隠す設定を保存できませんでした。", "Не удалось сохранить настройку скрытия из недавних.", "บันทึกการตั้งค่าซ่อนจากแอปล่าสุดไม่สำเร็จ");
    row("recents_err_no_am", "활동 관리자를 사용할 수 없어요: {1}", "Activity manager is unavailable: {1}", "无法使用活动管理器：{1}", "アクティビティ マネージャーを利用できません: {1}", "Менеджер действий недоступен: {1}", "ใช้ตัวจัดการกิจกรรมไม่ได้: {1}");
    row("recents_err_no_am_generic", "활동 관리자를 사용할 수 없어요.", "Activity manager is unavailable.", "无法使用活动管理器。", "アクティビティ マネージャーを利用できません。", "Менеджер действий недоступен.", "ใช้ตัวจัดการกิจกรรมไม่ได้");
    row("recents_err_read_failed", "최근 앱 목록을 읽지 못했어요: {1}", "Could not read the recents list: {1}", "无法读取最近任务列表：{1}", "最近のアプリ一覧を読み取れませんでした: {1}", "Не удалось прочитать список недавних: {1}", "อ่านรายการแอปล่าสุดไม่ได้: {1}");
    row("recents_err_no_permission", "최근 앱 숨기기 권한이 없어요: {1}", "No permission to hide from recents: {1}", "没有隐藏于最近任务的权限：{1}", "最近のアプリから隠す権限がありません: {1}", "Нет прав на скрытие из недавних: {1}", "ไม่มีสิทธิ์ซ่อนจากแอปล่าสุด: {1}");
    row("recents_err_change_failed", "최근 앱 설정을 바꾸지 못했어요: {1}", "Could not change the recents setting: {1}", "无法更改最近任务设置：{1}", "最近のアプリ設定を変更できませんでした: {1}", "Не удалось изменить настройку недавних: {1}", "เปลี่ยนการตั้งค่าแอปล่าสุดไม่สำเร็จ: {1}");

    // ---- ICON card ----
    row("icon_title", "앱 아이콘", "App icon", "应用图标", "アプリアイコン", "Значок приложения", "ไอคอนแอป");
    row("icon_switch_failed_title", "아이콘을 바꾸지 못했어요", "Could not change the icon", "无法更换图标", "アイコンを変更できませんでした", "Не удалось сменить значок", "เปลี่ยนไอคอนไม่สำเร็จ");
    row("icon_switched_title", "앱 아이콘을 바꿨어요", "App icon changed", "已更换应用图标", "アプリアイコンを変更しました", "Значок приложения изменён", "เปลี่ยนไอคอนแอปแล้ว");
    row("icon_current_caption", "지금은 {1} 아이콘을 쓰고 있어요. 선택은 이 기기에 저장돼요.", "Currently using the {1} icon. The choice is saved on this device.", "当前使用{1}图标。选择保存在此设备上。", "現在は {1} アイコンを使用中です。選択はこの端末に保存されます。", "Сейчас используется значок «{1}». Выбор сохраняется на этом устройстве.", "ขณะนี้ใช้ไอคอน {1} อยู่ ตัวเลือกจะถูกบันทึกในอุปกรณ์นี้");
    row("icon_amber", "앰버", "Amber", "琥珀", "アンバー", "Янтарь", "อำพัน");
    row("icon_indigo", "인디고", "Indigo", "靛蓝", "インディゴ", "Индиго", "คราม");
    row("icon_aurora", "오로라", "Aurora", "极光", "オーロラ", "Аврора", "ออโรรา");
    row("icon_titanium", "티타늄", "Titanium", "钛金", "チタン", "Титан", "ไทเทเนียม");
    row("icon_violet", "바이올렛", "Violet", "紫罗兰", "バイオレット", "Фиолетовый", "ม่วง");
    row("icon_launcher_delay", "일부 런처는 아이콘 반영까지 몇 초 걸릴 수 있어요.", "Some launchers may take a few seconds to show the new icon.", "部分桌面可能需要几秒钟才会显示新图标。", "一部のランチャーでは、アイコンの反映に数秒かかることがあります。", "Некоторые лаунчеры могут обновлять значок несколько секунд.", "ตัวเรียกใช้บางตัวอาจใช้เวลาสองสามวินาทีจึงจะแสดงไอคอนใหม่");
    row("icon_switch_notice", "{1} 아이콘으로 바꿨어요. {2}", "Changed to the {1} icon. {2}", "已更换为{1}图标。{2}", "{1} アイコンに変更しました。{2}", "Значок изменён на «{1}». {2}", "เปลี่ยนเป็นไอคอน {1} แล้ว {2}");
    row("icon_err_no_pm", "패키지 관리자를 사용할 수 없어요.", "Package manager is unavailable.", "无法使用软件包管理器。", "パッケージマネージャーを利用できません。", "Менеджер пакетов недоступен.", "ใช้ตัวจัดการแพ็กเกจไม่ได้");
    row("icon_err_switch", "아이콘을 바꾸지 못했어요: {1}", "Could not change the icon: {1}", "无法更换图标：{1}", "アイコンを変更できませんでした: {1}", "Не удалось сменить значок: {1}", "เปลี่ยนไอคอนไม่สำเร็จ: {1}");
    row("icon_err_switch_generic", "아이콘을 바꾸지 못했어요.", "Could not change the icon.", "无法更换图标。", "アイコンを変更できませんでした。", "Не удалось сменить значок.", "เปลี่ยนไอคอนไม่สำเร็จ");
    row("icon_err_disable_old", "이전 아이콘을 정리하지 못했어요: {1}", "Could not clean up the previous icon: {1}", "无法清理旧图标：{1}", "前のアイコンを整理できませんでした: {1}", "Не удалось убрать прежний значок: {1}", "ล้างไอคอนเดิมไม่สำเร็จ: {1}");
    row("icon_err_save", "아이콘 설정을 저장하지 못했어요: {1}", "Could not save the icon setting: {1}", "无法保存图标设置：{1}", "アイコン設定を保存できませんでした: {1}", "Не удалось сохранить настройку значка: {1}", "บันทึกการตั้งค่าไอคอนไม่สำเร็จ: {1}");

    // ---- LANGUAGE card ----
    row("lang_title", "언어", "Language", "语言", "言語", "Язык", "ภาษา");
    row("lang_summary", "앱 표시 언어를 선택하세요. 자동은 기기 언어를 따르고, 지원하지 않는 언어는 English로 표시해요.", "Choose the app language. Auto follows the device language; unsupported languages show in English.", "选择应用显示语言。自动跟随设备语言；不支持的语言显示为 English。", "アプリの表示言語を選択します。自動は端末の言語に従い、未対応の言語は English で表示します。", "Выберите язык приложения. Авто следует языку устройства; неподдерживаемые языки показываются на English.", "เลือกภาษาที่แสดงในแอป อัตโนมัติจะตามภาษาของอุปกรณ์ ภาษาที่ไม่รองรับจะแสดงเป็น English");
    row("lang_auto", "자동 (기기 언어)", "Auto (device language)", "自动（设备语言）", "自動（端末の言語）", "Авто (язык устройства)", "อัตโนมัติ (ภาษาของอุปกรณ์)");
    row("lang_saved_caption", "선택은 이 기기에 저장되고 바로 적용돼요.", "The choice is saved on this device and applied immediately.", "选择保存在此设备上并立即应用。", "選択はこの端末に保存され、すぐに適用されます。", "Выбор сохраняется на устройстве и применяется сразу.", "ตัวเลือกจะบันทึกในอุปกรณ์นี้และมีผลทันที");

    // ---- GUIDE card ----
    row("guide_title", "초보자 상세 설명서", "Beginner's full guide", "新手详细指南", "初心者向け詳しい説明書", "Подробное руководство для новичков", "คู่มือละเอียดสำหรับมือใหม่");
    row("guide_summary", "처음 설치하는 분도 순서대로 따라 할 수 있게 정리했어요. 버튼을 누르면 공식 페이지가 브라우저에서 열립니다.", "Everything in order so even a first-time user can follow along. Buttons open the official pages in your browser.", "按顺序整理，第一次安装的人也能照着做。按钮会在浏览器中打开官方页面。", "初めての人でも順番に進められるようにまとめました。ボタンを押すと公式ページがブラウザで開きます。", "Всё по порядку, чтобы справился даже новичок. Кнопки открывают официальные страницы в браузере.", "เรียบเรียงตามลำดับให้แม้เพิ่งเคยติดตั้งก็ทำตามได้ ปุ่มจะเปิดหน้าทางการในเบราว์เซอร์");
    row("guide_glance_title", "한눈에 보기", "At a glance", "一览", "ひと目でわかる概要", "Коротко о приложении", "ภาพรวมสั้น ๆ");
    row("guide_glance_body", "PadRemote는 OPPO Pad Mini(OPD2515 · ColorOS 17)에서 임시 루팅(su)만으로 서클 투 서치와 제미나이를 실행하는 경량 앱이에요. Xposed · Vector · Zygisk · 런처 훅을 전혀 쓰지 않아요.", "PadRemote is a lightweight app that launches Circle to Search and Gemini on the OPPO Pad Mini (OPD2515 · ColorOS 17) using only temporary root (su). It uses no Xposed, Vector, Zygisk or launcher hooks at all.", "PadRemote 是在 OPPO Pad Mini（OPD2515 · ColorOS 17）上仅靠临时 root（su）启动即圈即搜和 Gemini 的轻量应用。完全不使用 Xposed、Vector、Zygisk 或桌面钩子。", "PadRemote は OPPO Pad Mini（OPD2515 · ColorOS 17）で一時 root（su）だけでかこって検索と Gemini を起動する軽量アプリです。Xposed・Vector・Zygisk・ランチャーフックは一切使いません。", "PadRemote — лёгкое приложение, которое запускает «Поиск по обводке» и Gemini на OPPO Pad Mini (OPD2515 · ColorOS 17) только через временный root (su). Без Xposed, Vector, Zygisk и хуков лаунчера.", "PadRemote เป็นแอปน้ำหนักเบาที่เรียก Circle to Search และ Gemini บน OPPO Pad Mini (OPD2515 · ColorOS 17) ด้วย root ชั่วคราว (su) เท่านั้น ไม่ใช้ Xposed, Vector, Zygisk หรือฮุกตัวเรียกใช้เลย");
    row("guide_diff_title", "Ember와의 핵심 차이", "Key difference from Ember", "与 Ember 的核心区别", "Ember との決定的な違い", "Ключевое отличие от Ember", "ข้อแตกต่างหลักจาก Ember");
    row("guide_diff_body", "Ember는 Zygisk Next · Vector · Ember 런처 훅을 system_server와 런처에 넣어 하단 바 길게 누르기를 가로채지만, 이 태블릿에서는 그 방식이 system_server DeadObjectException(oplus.fg) 소프트 리부팅 크래시를 일으켰어요. PadRemote는 그 계열 코드를 모두 빼고 su(KernelSU) + 안전한 Breeno/전원 버튼 로그 감지로 CTS와 제미나이를 직접 호출해요(showSessionFromSession + 상주 워밍업 헬퍼). 그래서 Ember 런처 훅 크래시 걱정을 줄일 수 있어요.", "Ember injects Zygisk Next · Vector · Ember launcher hooks into system_server and the launcher to intercept the bottom-bar long press, but on this tablet that caused system_server DeadObjectException (oplus.fg) soft-reboot crashes. PadRemote drops that whole family of code and calls CTS and Gemini directly with su (KernelSU) plus safe Breeno/power-button log detection (showSessionFromSession + a resident warm-up helper), so there is far less to worry about from launcher-hook crashes.", "Ember 会把 Zygisk Next · Vector · Ember 桌面钩子注入 system_server 和桌面来拦截长按底部导航栏，但在这台平板上这种方式导致了 system_server DeadObjectException（oplus.fg）软重启崩溃。PadRemote 完全移除了那一类代码，改用 su（KernelSU）加安全的 Breeno/电源键日志检测直接调用 CTS 和 Gemini（showSessionFromSession + 常驻预热助手），因此大大减少了桌面钩子崩溃的担忧。", "Ember は Zygisk Next・Vector・Ember ランチャーフックを system_server とランチャーに入れて下部バー長押しを横取りしますが、このタブレットではその方式が system_server DeadObjectException（oplus.fg）のソフトリブートクラッシュを起こしました。PadRemote はその系統のコードをすべて外し、su（KernelSU）と安全な Breeno・電源ボタンのログ検知で CTS と Gemini を直接呼び出します（showSessionFromSession + 常駐ウォームアップヘルパー）。そのためランチャーフックのクラッシュの心配が少なくなります。", "Ember внедряет Zygisk Next · Vector и хуки лаунчера в system_server и лаунчер, чтобы перехватывать долгое нажатие нижней панели, но на этом планшете это вызывало краши с soft reboot из-за system_server DeadObjectException (oplus.fg). PadRemote убирает весь этот код и вызывает CTS и Gemini напрямую через su (KernelSU) и безопасное обнаружение по журналам Breeno/кнопки питания (showSessionFromSession + постоянный прогретый помощник), поэтому рисков краша от хуков лаунчера гораздо меньше.", "Ember ใส่ Zygisk Next · Vector · ฮุกตัวเรียกใช้ Ember ลงใน system_server และตัวเรียกใช้เพื่อดักการกดแถบด้านล่างค้าง แต่บนแท็บเล็ตนี้วิธีนั้นทำให้ system_server เกิด DeadObjectException (oplus.fg) และรีบูตแบบซอฟต์รีบูต PadRemote ตัดโค้ดกลุ่มนั้นออกทั้งหมด แล้วใช้ su (KernelSU) กับการตรวจจับบันทึก Breeno/ปุ่มเปิดปิดอย่างปลอดภัยเพื่อเรียก CTS และ Gemini โดยตรง (showSessionFromSession + ตัวช่วยอุ่นเครื่องที่ทำงานอยู่) จึงลดความกังวลเรื่องฮุกตัวเรียกใช้พังได้มาก");
    row("guide_nohook_title", "Zygisk Next · Vector · Ember 훅은 필요 없어요", "Zygisk Next · Vector · Ember hooks are not needed", "不需要 Zygisk Next · Vector · Ember 钩子", "Zygisk Next・Vector・Ember フックは不要です", "Zygisk Next · Vector · Ember хуки не нужны", "ไม่ต้องใช้ Zygisk Next · Vector · Ember ฮุก");
    row("guide_nohook_body", "디시 원문의 Zygisk Next · Vector · Ember 설치 단계는 PadRemote에 필요 없습니다. Shizuku + Shark-en + KernelSU v3.3.1 + Google 앱 + PadRemote면 충분해요. 제미나이 앱은 Play 스토어에서 설치할 수 있지만 필수는 아닙니다.", "The Zygisk Next · Vector · Ember steps in the DCInside guide are not needed for PadRemote. Shizuku + Shark-en + KernelSU v3.3.1 + Google app + PadRemote is enough. The Gemini app can be installed from the Play Store but is optional.", "DCInside 原帖中的 Zygisk Next · Vector · Ember 安装步骤对 PadRemote 并不需要。Shizuku + Shark-en + KernelSU v3.3.1 + Google 应用 + PadRemote 就够了。Gemini 应用可在 Play 商店安装，但不是必须的。", "ディシィ原典の Zygisk Next・Vector・Ember の導入ステップは PadRemote には不要です。Shizuku + Shark-en + KernelSU v3.3.1 + Google アプリ + PadRemote で十分です。Gemini アプリは Play ストアから入れられますが必須ではありません。", "Шаги с Zygisk Next · Vector · Ember из оригинального гайда DCInside для PadRemote не нужны. Достаточно Shizuku + Shark-en + KernelSU v3.3.1 + приложение Google + PadRemote. Приложение Gemini можно поставить из Play Store, но оно не обязательно.", "ขั้นตอน Zygisk Next · Vector · Ember ในโพสต์ DCInside ไม่จำเป็นสำหรับ PadRemote ใช้ Shizuku + Shark-en + KernelSU v3.3.1 + แอป Google + PadRemote ก็พอ แอป Gemini ติดตั้งจาก Play Store ได้แต่ไม่บังคับ");
    row("guide_links_title", "준비물 바로가기", "Quick links to the required apps", "必备应用快捷链接", "準備物へのショートカット", "Ссылки на нужные приложения", "ลิงก์ลัดไปยังแอปที่ต้องใช้");
    row("guide_links_body", "버튼을 누르면 브라우저에서 공식 페이지가 열려요. PadRemote의 INTERNET 권한은 앱 업데이트 확인·다운로드에만 쓰고, 가이드 링크는 지금처럼 브라우저로 열어요.", "A button opens the official page in your browser. PadRemote uses INTERNET only to check for and download app updates; guide links still open in the browser.", "点按按钮会在浏览器中打开官方页面。PadRemote 的 INTERNET 权限只用于检查并下载应用更新，指南链接仍用浏览器打开。", "ボタンを押すと公式ページがブラウザで開きます。PadRemote の INTERNET 権限はアプリの更新確認・ダウンロードだけに使い、ガイドのリンクはこれまでどおりブラウザで開きます。", "Кнопка откроет официальную страницу в браузере. PadRemote использует INTERNET только для проверки и загрузки обновлений; ссылки руководства по-прежнему открываются в браузере.", "กดปุ่มแล้วจะเปิดหน้าทางการในเบราว์เซอร์ PadRemote ใช้สิทธิ์ INTERNET เฉพาะการตรวจสอบและดาวน์โหลดอัปเดตแอป ส่วนลิงก์คู่มือยังเปิดในเบราว์เซอร์เหมือนเดิม");
    row("guide_link_google", "Google 앱 (Play 스토어)", "Google app (Play Store)", "Google 应用（Play 商店）", "Google アプリ（Play ストア）", "Приложение Google (Play Store)", "แอป Google (Play Store)");
    row("guide_link_shizuku_github", "Shizuku (GitHub 최신)", "Shizuku (GitHub latest)", "Shizuku（GitHub 最新）", "Shizuku（GitHub 最新）", "Shizuku (GitHub, последний)", "Shizuku (GitHub ล่าสุด)");
    row("guide_link_shizuku_play", "Shizuku (Play 스토어)", "Shizuku (Play Store)", "Shizuku（Play 商店）", "Shizuku（Play ストア）", "Shizuku (Play Store)", "Shizuku (Play Store)");
    row("guide_link_kernelsu", "KernelSU v3.3.1 (고정 권장)", "KernelSU v3.3.1 (pinned)", "KernelSU v3.3.1（建议固定）", "KernelSU v3.3.1（固定推奨）", "KernelSU v3.3.1 (фиксированная)", "KernelSU v3.3.1 (แนะนำเวอร์ชันนี้)");
    row("guide_link_sharken", "Shark-en v2.6.1 (고정)", "Shark-en v2.6.1 (pinned)", "Shark-en v2.6.1（固定）", "Shark-en v2.6.1（固定）", "Shark-en v2.6.1 (фиксированная)", "Shark-en v2.6.1 (ล็อกเวอร์ชัน)");
    row("guide_link_padfont", "짝꿍 앱 PadFont (최신)", "Companion app PadFont (latest)", "配套应用 PadFont（最新）", "相棒アプリ PadFont（最新）", "Парное приложение PadFont (последнее)", "แอปคู่หู PadFont (ล่าสุด)");
    row("guide_link_opd2515", "OPD2515_CST (비루팅 대안)", "OPD2515_CST (non-root alternative)", "OPD2515_CST（免 root 替代方案）", "OPD2515_CST（非 root の代替）", "OPD2515_CST (альтернатива без root)", "OPD2515_CST (ทางเลือกไม่ต้อง root)");
    row("guide_link_dcinside", "디시 원문 가이드", "Original DCInside guide", "DCInside 原帖指南", "ディシィ原典ガイド", "Оригинальный гайд DCInside", "คู่มือต้นฉบับ DCInside");
    row("guide_link_readme", "GitHub README (전체 문서)", "GitHub README (full docs)", "GitHub README（完整文档）", "GitHub README（全体ドキュメント）", "GitHub README (полная документация)", "GitHub README (เอกสารทั้งหมด)");
    row("guide_link_padremote", "PadRemote 최신 버전 받기", "Get the latest PadRemote", "下载最新 PadRemote", "PadRemote 最新版を入手", "Скачать последнюю версию PadRemote", "ดาวน์โหลด PadRemote ล่าสุด");
    row("guide_link_copied_toast", "링크를 클립보드에 복사했어요.", "Link copied to the clipboard.", "已将链接复制到剪贴板。", "リンクをクリップボードにコピーしました。", "Ссылка скопирована в буфер обмена.", "คัดลอกลิงก์ไปยังคลิปบอร์ดแล้ว");
    row("guide_link_unavailable_toast", "브라우저를 열 수 없어 주소를 클립보드에 복사했어요.", "Could not open a browser, so the address was copied to the clipboard.", "无法打开浏览器，已将地址复制到剪贴板。", "ブラウザを開けなかったため、アドレスをクリップボードにコピーしました。", "Не удалось открыть браузер — адрес скопирован в буфер обмена.", "เปิดเบราว์เซอร์ไม่ได้ จึงคัดลอกที่อยู่ไปยังคลิปบอร์ดแล้ว");
    row("guide_steps_title", "단계별 초보자 가이드", "Step-by-step guide for beginners", "新手分步指南", "初心者向けステップガイド", "Пошаговое руководство", "คู่มือทีละขั้นสำหรับมือใหม่");
    row("guide_p1_title", "1단계 · 준비", "Step 1 · Prepare", "第 1 步 · 准备", "ステップ 1 · 準備", "Шаг 1 · Подготовка", "ขั้นที่ 1 · เตรียมพร้อม");
    row("guide_p1_body", "설정 → 태블릿 정보 → 빌드 번호를 7번 탭해 개발자 옵션을 켜고, 개발자 옵션에서 USB 디버깅(또는 무선 디버깅)을 켜세요. Google 앱을 설치하고 로그인해 둡니다.", "Settings → About tablet → tap Build number 7 times to enable Developer options, then turn on USB debugging (or Wireless debugging) there. Install the Google app and sign in.", "设置 → 关于平板 → 连点版本号 7 次以开启开发者选项，然后在开发者选项中打开 USB 调试（或无线调试）。安装 Google 应用并登录。", "設定 → タブレット情報 → ビルド番号を7回タップして開発者向けオプションを有効にし、USB デバッグ（またはワイヤレスデバッグ）をオンにします。Google アプリをインストールしてログインしておきます。", "Настройки → О планшете → 7 раз нажмите «Номер сборки», чтобы включить «Для разработчиков», затем включите там отладку по USB (или по беспроводной сети). Установите приложение Google и войдите в аккаунт.", "การตั้งค่า → เกี่ยวกับแท็บเล็ต → แตะหมายเลขบิลด์ 7 ครั้งเพื่อเปิดตัวเลือกนักพัฒนา จากนั้นเปิดการดีบัก USB (หรือการดีบักไร้สาย) ติดตั้งแอป Google และลงชื่อเข้าใช้");
    row("guide_p2_title", "2단계 · 앱 설치", "Step 2 · Install the apps", "第 2 步 · 安装应用", "ステップ 2 · アプリのインストール", "Шаг 2 · Установка приложений", "ขั้นที่ 2 · ติดตั้งแอป");
    row("guide_p2_body", "Shizuku, KernelSU v3.3.1, Shark-en v2.6.1, PadRemote를 설치하세요. ColorOS 보안 경고나 슬라이드 인증이 뜨면 그대로 통과하면 돼요. Zygisk Next · Vector · Ember는 설치하지 않습니다.", "Install Shizuku, KernelSU v3.3.1, Shark-en v2.6.1 and PadRemote. If a ColorOS security warning or slide verification appears, just pass it. Do not install Zygisk Next · Vector · Ember.", "安装 Shizuku、KernelSU v3.3.1、Shark-en v2.6.1 和 PadRemote。若出现 ColorOS 安全警告或滑动验证，直接通过即可。不要安装 Zygisk Next · Vector · Ember。", "Shizuku、KernelSU v3.3.1、Shark-en v2.6.1、PadRemote をインストールします。ColorOS のセキュリティ警告やスライド認証が出たらそのまま通します。Zygisk Next・Vector・Ember はインストールしません。", "Установите Shizuku, KernelSU v3.3.1, Shark-en v2.6.1 и PadRemote. Если появятся предупреждение безопасности ColorOS или проверка слайдером, просто пройдите её. Zygisk Next · Vector · Ember устанавливать не нужно.", "ติดตั้ง Shizuku, KernelSU v3.3.1, Shark-en v2.6.1 และ PadRemote หากมีคำเตือนความปลอดภัยของ ColorOS หรือการยืนยันแบบเลื่อน ก็ผ่านไปตามปกติ ไม่ต้องติดตั้ง Zygisk Next · Vector · Ember");
    row("guide_p3_title", "3단계 · 임시 루팅 (Shark-en → KernelSU)", "Step 3 · Temporary root (Shark-en → KernelSU)", "第 3 步 · 临时 root（Shark-en → KernelSU）", "ステップ 3 · 一時 root（Shark-en → KernelSU）", "Шаг 3 · Временный root (Shark-en → KernelSU)", "ขั้นที่ 3 · root ชั่วคราว (Shark-en → KernelSU)");
    row("guide_p3_body", "Shizuku를 켜고 Shark-en에서 Shizuku 연결(authorized)을 확인한 뒤 Root manager를 KernelSU로 고르고 [One-click root]를 누르세요. 로그에 DONE이 뜨고 KernelSU 매니저가 활성화되면 끝이에요. 실패하면 같은 부팅에서 연타하지 말고, 재부팅 후 한 번만 다시 시도하세요.", "Start Shizuku, confirm Shark-en shows Shizuku connected (authorized), choose KernelSU as the Root manager and tap [One-click root]. When the log shows DONE and KernelSU manager is active, you are done. If it fails, do not tap repeatedly in the same boot: restart the tablet and try once more.", "启动 Shizuku，在 Shark-en 中确认 Shizuku 连接（authorized），把 Root manager 选为 KernelSU 并点按 [One-click root]。日志出现 DONE 且 KernelSU 管理器激活即完成。若失败，不要在同一次启动中反复点按，重启后只再试一次。", "Shizuku を起動し、Shark-en で Shizuku 接続（authorized）を確認して Root manager を KernelSU に選び [One-click root] を押します。ログに DONE が出て KernelSU マネージャーが有効になれば完了です。失敗したら同じ起動で連打せず、再起動してから一度だけやり直してください。", "Запустите Shizuku, убедитесь, что Shark-en показывает подключение Shizuku (authorized), выберите KernelSU как Root manager и нажмите [One-click root]. Если в журнале появилось DONE и менеджер KernelSU активен — готово. При неудаче не нажимайте подряд в той же загрузке: перезагрузите планшет и попробуйте ещё раз один раз.", "เปิด Shizuku ตรวจสอบใน Shark-en ว่าเชื่อมต่อ Shizuku (authorized) แล้วเลือก Root manager เป็น KernelSU และกด [One-click root] เมื่อบันทึกขึ้น DONE และตัวจัดการ KernelSU ใช้งานได้ก็เสร็จ หากล้มเหลวอย่ากดซ้ำในการบูตเดียวกัน ให้รีบูตแล้วลองใหม่อีกครั้งเดียว");
    row("guide_p4_title", "4단계 · PadRemote 슈퍼유저 허용", "Step 4 · Allow PadRemote as superuser", "第 4 步 · 允许 PadRemote 超级用户", "ステップ 4 · PadRemote のスーパーユーザー許可", "Шаг 4 · Разрешите PadRemote суперпользователя", "ขั้นที่ 4 · อนุญาต PadRemote เป็นซูเปอร์ยูสเซอร์");
    row("guide_p4_body", "KernelSU 매니저의 [슈퍼유저] 탭에서 PadRemote를 허용하세요. PadRemote의 STATUS 카드에서 [임시 루팅 (su)]이 허용됨으로 바뀌면 준비된 거예요.", "Allow PadRemote in the [Superuser] tab of the KernelSU manager. When the PadRemote STATUS card shows [Temporary root (su)] as Allowed, it is ready.", "在 KernelSU 管理器的[超级用户]选项卡中允许 PadRemote。PadRemote 的 STATUS 卡片中[临时 root（su）]变为已允许即准备完成。", "KernelSU マネージャーの [スーパーユーザー] タブで PadRemote を許可します。PadRemote の STATUS カードで [一時 root（su）] が許可済みになれば準備完了です。", "Разрешите PadRemote на вкладке [Суперпользователь] в менеджере KernelSU. Когда в карточке STATUS приложения PadRemote пункт [Временный root (su)] станет «Разрешено», всё готово.", "อนุญาต PadRemote ในแท็บ [ซูเปอร์ยูสเซอร์] ของตัวจัดการ KernelSU เมื่อการ์ด STATUS ของ PadRemote แสดง [root ชั่วคราว (su)] เป็นอนุญาตแล้ว ก็พร้อมใช้งาน");
    row("guide_p5_title", "5단계 · PadRemote 설정과 동작 확인", "Step 5 · PadRemote setup and test", "第 5 步 · PadRemote 设置与验证", "ステップ 5 · PadRemote の設定と動作確認", "Шаг 5 · Настройка и проверка PadRemote", "ขั้นที่ 5 · ตั้งค่าและทดสอบ PadRemote");
    row("guide_p5_body", "SETUP에서 [Google 기본 어시스턴트로 설정]과 [화면 읽기 켜기]를 누르고 알림 권한을 허용하세요. 하단 바·전원 버튼 길게 누르기를 쓰려면 [Breeno 비활성화] 후 TRIGGERS에서 Breeno 로그 감시를 켭니다(선택). TRIGGERS의 [서클 투 서치 테스트]·[제미나이 테스트]와 빠른 설정 타일로 동작을 확인하세요.", "In SETUP tap [Set Google as default assistant] and [Turn on screen reading], and allow notifications. To use the bottom-bar and power-button long press, tap [Disable Breeno] and turn on the Breeno log watcher in TRIGGERS (optional). Check with [Test Circle to Search] and [Test Gemini] in TRIGGERS and the Quick Settings tiles.", "在 SETUP 中点按[设为默认 Google 助理]和[开启屏幕读取]，并允许通知权限。要使用长按底部导航栏和电源键，请点按[停用 Breeno]，再在 TRIGGERS 中开启 Breeno 日志监视（可选）。用 TRIGGERS 的[测试即圈即搜]和[测试 Gemini]以及快捷设置磁贴确认动作。", "SETUP で [Google をデフォルトのアシスタントに設定] と [画面読み取りをオン] を押し、通知権限を許可します。下部バー・電源ボタン長押しを使うには [Breeno を無効にする] の後、TRIGGERS で Breeno ログ監視をオンにします（任意）。TRIGGERS の [かこって検索をテスト]・[Gemini をテスト] とクイック設定タイルで動作を確認してください。", "В SETUP нажмите [Назначить Google ассистентом] и [Включить чтение экрана], разрешите уведомления. Для долгого нажатия нижней панели и кнопки питания нажмите [Отключить Breeno] и включите наблюдение за журналом Breeno в TRIGGERS (необязательно). Проверьте кнопками [Тест поиска по обводке] и [Тест Gemini] и плитками быстрых настроек.", "ใน SETUP กด [ตั้ง Google เป็นผู้ช่วยเริ่มต้น] และ [เปิดการอ่านหน้าจอ] แล้วอนุญาตการแจ้งเตือน หากจะใช้การกดแถบด้านล่างและปุ่มเปิดปิดค้าง ให้กด [ปิดใช้งาน Breeno] แล้วเปิดตัวเฝ้าดูบันทึก Breeno ใน TRIGGERS (ไม่บังคับ) ทดสอบด้วย [ทดสอบ Circle to Search] และ [ทดสอบ Gemini] และไทล์การตั้งค่าด่วน");
    row("guide_p6_title", "6단계 · 완전 재부팅 후 다시 켜기", "Step 6 · After a full reboot", "第 6 步 · 完全重启后重新开启", "ステップ 6 · 完全再起動後の復帰", "Шаг 6 · После полной перезагрузки", "ขั้นที่ 6 · หลังรีบูตเต็มรูปแบบ");
    row("guide_p6_body", "임시 루팅이라 완전 재부팅하면 루트가 풀려요. 앱과 설정은 그대로 남으니 Shark-en으로 임시 루팅만 다시 잡고 KernelSU에서 PadRemote를 허용하면 바로 다시 쓸 수 있어요. 설정을 바꿀 때는 일반 재부팅 대신 소프트 리부팅(Soft Reboot)을 쓰세요.", "Temporary root is lost on a full reboot. Apps and settings stay, so just root again with Shark-en and allow PadRemote in KernelSU to use it right away. Use Soft Reboot instead of a normal reboot when applying settings.", "临时 root 在完全重启后会失效。应用和设置都会保留，只需用 Shark-en 重新临时 root 并在 KernelSU 中允许 PadRemote，即可马上继续使用。更改设置时请使用软重启（Soft Reboot）而不是普通重启。", "一時 root は完全再起動で解除されます。アプリと設定は残るので、Shark-en で一時 root をやり直し KernelSU で PadRemote を許可すればすぐ使えます。設定を変えるときは通常再起動ではなくソフトリブート（Soft Reboot）を使ってください。", "При полной перезагрузке временный root снимается. Приложения и настройки остаются: просто снова получите root через Shark-en и разрешите PadRemote в KernelSU. Для применения настроек используйте Soft Reboot вместо обычной перезагрузки.", "root ชั่วคราวจะหลุดเมื่อรีบูตเต็มรูปแบบ แอปและการตั้งค่ายังอยู่ครบ เพียงทำ root ชั่วคราวด้วย Shark-en อีกครั้งและอนุญาต PadRemote ใน KernelSU ก็ใช้ต่อได้ทันที เมื่อเปลี่ยนการตั้งค่าให้ใช้ Soft Reboot แทนการรีบูตปกติ");
    row("guide_faq_title", "자주 묻는 질문 · 주의사항", "FAQ · Cautions", "常见问题 · 注意事项", "よくある質問・注意事項", "Частые вопросы и предостережения", "คำถามที่พบบ่อย · ข้อควรระวัง");
    row("guide_faq_1", "• KernelSU를 v3.3.2 이상으로 업데이트하지 마세요. 커널 LKM 버전이 어긋나 소프트 리부팅이 안 될 수 있어 v3.3.1을 유지하는 걸 권장합니다.", "• Do not update KernelSU to v3.3.2 or newer. A kernel LKM version mismatch can break Soft Reboot, so keep v3.3.1.", "• 不要把 KernelSU 更新到 v3.3.2 以上。内核 LKM 版本不匹配可能导致软重启失效，建议保持 v3.3.1。", "• KernelSU を v3.3.2 以上に更新しないでください。カーネル LKM のバージョンが合わずソフトリブートが効かなくなることがあるため、v3.3.1 のままがおすすめです。", "• Не обновляйте KernelSU до v3.3.2 или новее. Несовпадение версии LKM ядра может сломать Soft Reboot — держите v3.3.1.", "• อย่าอัปเดต KernelSU เป็น v3.3.2 ขึ้นไป เพราะเวอร์ชัน LKM ของเคอร์เนลอาจไม่ตรงและ Soft Reboot อาจไม่ทำงาน แนะนำให้ใช้ v3.3.1 ต่อไป");
    row("guide_faq_2", "• Breeno가 꺼지는 건 정상이에요. 하단 바 길게 누르기 감지 로그를 남기려면 Breeno를 비활성화해야 합니다. 삭제하지 말고 비활성화만 하세요.", "• Breeno being off is normal. Bottom-bar long-press detection needs Breeno disabled so its log line appears. Disable it; do not uninstall it.", "• Breeno 被停用是正常的。要留下长按底部导航栏的检测日志，必须停用 Breeno。不要卸载，只停用即可。", "• Breeno が無効になるのは正常です。下部バー長押しの検知ログを残すには Breeno を無効にする必要があります。削除せず無効にするだけにしてください。", "• То, что Breeno отключён, — нормально. Для обнаружения долгого нажатия нижней панели нужен журнал с выключенным Breeno. Не удаляйте его, только отключите.", "• การที่ Breeno ถูกปิดใช้งานเป็นเรื่องปกติ ต้องปิดใช้งาน Breeno เพื่อให้ยังมีบันทึกสำหรับตรวจจับการกดแถบด้านล่างค้าง อย่าถอนการติดตั้ง ให้ปิดใช้งานเท่านั้น");
    row("guide_faq_3", "• 완전 재부팅되면 루트와 로그 감시가 모두 꺼져요. Shark-en으로 임시 루팅을 다시 잡고 PadRemote를 열어 Breeno 로그 감시를 다시 켜면 됩니다.", "• A full reboot turns off both root and the log watcher. Root again with Shark-en, open PadRemote and turn the Breeno log watcher back on.", "• 完全重启后 root 和日志监视都会关闭。用 Shark-en 重新临时 root，打开 PadRemote 重新开启 Breeno 日志监视即可。", "• 完全再起動すると root もログ監視もオフになります。Shark-en で一時 root をやり直し、PadRemote を開いて Breeno ログ監視を再度オンにしてください。", "• Полная перезагрузка выключает и root, и наблюдение за журналом. Снова получите root через Shark-en, откройте PadRemote и включите наблюдение за журналом Breeno.", "• การรีบูตเต็มรูปแบบจะปิดทั้ง root และตัวเฝ้าดูบันทึก ให้ทำ root ชั่วคราวด้วย Shark-en อีกครั้ง เปิด PadRemote แล้วเปิดตัวเฝ้าดูบันทึก Breeno ใหม่");
    row("guide_faq_4", "• 최근 앱 목록에서 PadRemote를 숨기려면 RECENTS 카드의 토글을 켜세요. 이 화면 작업에만 적용되고 타일 동작은 그대로 유지돼요.", "• To hide PadRemote from recents, turn on the toggle in the RECENTS card. It applies only to this screen's task and tiles keep working.", "• 想在最近任务中隐藏 PadRemote，请开启 RECENTS 卡片中的开关。它只作用于本屏幕的任务，磁贴照常工作。", "• 最近のアプリ一覧から PadRemote を隠すには RECENTS カードのトグルをオンにします。この画面のタスクだけに適用され、タイルはそのまま動きます。", "• Чтобы скрыть PadRemote из недавних, включите переключатель в карточке RECENTS. Он влияет только на задачу этого экрана, а плитки продолжают работать.", "• หากต้องการซ่อน PadRemote จากรายการแอปล่าสุด ให้เปิดสวิตช์ในการ์ด RECENTS มีผลเฉพาะงานของหน้านี้ และไทล์ยังทำงานตามเดิม");
    row("guide_faq_5", "• 루팅 없이 쓰고 싶다면 비루팅 대안 OPD2515_CST를 참고하세요. 위 준비물 바로가기의 OPD2515_CST 버튼으로 열 수 있어요.", "• If you prefer not to root, see the non-root alternative OPD2515_CST. Open it with the OPD2515_CST button in the quick links above.", "• 不想 root 的话，可以参考免 root 替代方案 OPD2515_CST。用上方快捷链接中的 OPD2515_CST 按钮打开。", "• root せずに使いたい場合は非 root の代替 OPD2515_CST を参考にしてください。上のショートカットの OPD2515_CST ボタンから開けます。", "• Если не хотите root, посмотрите альтернативу без root — OPD2515_CST. Откройте её кнопкой OPD2515_CST в ссылках выше.", "• หากไม่ต้องการ root ให้ดูทางเลือกที่ไม่ต้อง root อย่าง OPD2515_CST เปิดได้ด้วยปุ่ม OPD2515_CST ในลิงก์ลัดด้านบน");
    row("guide_faq_6", "• 다른 감시 앱(OpdCTS 등)과 동시에 켜면 같은 동작이 두 번 실행될 수 있어요. 감시 앱은 하나만 켜세요.", "• Running another watcher app (such as OpdCTS) at the same time can trigger the same action twice. Keep only one watcher on.", "• 与其他监视应用（如 OpdCTS）同时开启时，同一操作可能执行两次。请只开启一个监视应用。", "• 他の監視アプリ（OpdCTS など）と同時にオンにすると同じ動作が二重に実行されることがあります。監視アプリは1つだけにしてください。", "• Одновременная работа с другим приложением-наблюдателем (например, OpdCTS) может выполнить действие дважды. Оставьте включённым только одно.", "• หากเปิดแอปเฝ้าดูอื่น (เช่น OpdCTS) พร้อมกัน การทำงานเดียวกันอาจถูกเรียกสองครั้ง ให้เปิดตัวเฝ้าดูเพียงตัวเดียว");
    row("guide_faq_7", "• 감시와 타일 실행은 화면이 켜져 있고 잠금이 해제된 상태에서만 동작해요.", "• The watcher and tiles work only while the screen is on and unlocked.", "• 监视和磁贴只在屏幕开启且已解锁时工作。", "• 監視とタイルは画面がオンでロック解除された状態でのみ動作します。", "• Наблюдение и плитки работают только при включённом и разблокированном экране.", "• ตัวเฝ้าดูและไทล์ทำงานได้เฉพาะเมื่อหน้าจอเปิดและปลดล็อกแล้ว");
    row("guide_faq_8", "• PadRemote는 어떤 로그 내용도 저장하거나 외부로 보내지 않아요. Google 앱의 화면 읽기(화면 텍스트·스크린샷)는 Google 어시스턴트 기능입니다.", "• PadRemote never stores or sends log contents anywhere. Screen reading (screen text and screenshots) is a Google assistant feature.", "• PadRemote 不会保存或外传任何日志内容。Google 应用的屏幕读取（屏幕文字与截图）是 Google 助理的功能。", "• PadRemote はログの内容を保存も外部送信も一切しません。Google アプリの画面読み取り（画面テキスト・スクリーンショット）は Google アシスタントの機能です。", "• PadRemote не сохраняет и никуда не отправляет содержимое журналов. Чтение экрана (текст и снимки) — функция ассистента Google.", "• PadRemote ไม่บันทึกหรือส่งเนื้อหาบันทึกใด ๆ ออกไป การอ่านหน้าจอ (ข้อความหน้าจอและภาพหน้าจอ) เป็นฟีเจอร์ของผู้ช่วย Google");
    row("guide_faq_9", "• 백그라운드에서 감시가 자주 끊기면 설정 → 배터리에서 PadRemote의 앱 빠른 동결(App Quick Freeze)을 끄고 자동 실행·백그라운드 활동을 허용하세요. ColorOS가 com.oplus.athena로 앱을 동결하는 기기라면 adb shell pm disable-user --user 0 com.oplus.athena 로 끌 수 있지만 RAM 확장과 최근 앱 전체 닫기 기능이 함께 꺼질 수 있어요.", "• If the watcher keeps stopping in the background, turn off App Quick Freeze for PadRemote under Settings → Battery and allow auto-launch and background activity. On devices where ColorOS freezes apps via com.oplus.athena you can run adb shell pm disable-user --user 0 com.oplus.athena, but RAM expansion and the recents close-all button stop working too.", "• 若监视经常在后台中断，请在 设置 → 电池 中关闭 PadRemote 的“应用快速冻结(App Quick Freeze)”，并允许自启动和后台活动。若 ColorOS 通过 com.oplus.athena 冻结应用，可执行 adb shell pm disable-user --user 0 com.oplus.athena 关闭，但内存扩展和最近任务的一键清理也会同时失效。", "• バックグラウンドで監視がよく止まる場合は、設定 → バッテリー で PadRemote の「アプリクイックフリーズ（App Quick Freeze）」をオフにし、自動起動とバックグラウンド動作を許可してください。ColorOS が com.oplus.athena でアプリを凍結している端末では adb shell pm disable-user --user 0 com.oplus.athena で無効にできますが、RAM 拡張と最近のアプリの一括終了も使えなくなります。", "• Если наблюдение часто останавливается в фоне, отключите для PadRemote «Быструю заморозку приложений» (App Quick Freeze) в Настройки → Батарея и разрешите автозапуск и фоновую работу. Если ColorOS замораживает приложения через com.oplus.athena, можно выполнить adb shell pm disable-user --user 0 com.oplus.athena — но тогда перестанут работать расширение ОЗУ и кнопка «закрыть всё» в недавних.", "• หากตัวเฝ้าดูหยุดบ่อยในเบื้องหลัง ให้ปิด PadRemote ในการตั้งค่า → แบตเตอรี่ → แอปแช่แข็งเร็ว (App Quick Freeze) และอนุญาตให้เริ่มอัตโนมัติและทำงานเบื้องหลัง หาก ColorOS แช่แข็งแอปด้วย com.oplus.athena สามารถรัน adb shell pm disable-user --user 0 com.oplus.athena ได้ แต่การขยาย RAM และปุ่มปิดทั้งหมดในแอปล่าสุดจะหยุดทำงานด้วย");
    row("guide_ps_title", "PC(ADB) PowerShell 원클릭 설치", "PC (ADB) one-click PowerShell setup", "PC（ADB）PowerShell 一键安装", "PC（ADB）PowerShell ワンクリック導入", "Установка в один клик через PC (ADB) PowerShell", "ติดตั้งคลิกเดียวผ่าน PowerShell บน PC (ADB)");
    row("guide_ps_body", "Windows PC에 태블릿을 USB로 연결하고 USB 디버깅을 켠 뒤, PowerShell에서 아래 한 줄을 붙여 넣고 실행하세요. ADB가 없으면 Google 공식 platform-tools를 자동으로 받고, 연결된 기기를 확인한 뒤 KernelSU v3.3.1 · Shizuku · Shark-en v2.6.1 · PadRemote 최신 APK를 내려받아 설치해요.", "Connect the tablet to a Windows PC by USB, turn on USB debugging, then paste this one line into PowerShell and run it. If ADB is missing it downloads Google's official platform-tools, checks the connected device, then downloads and installs the KernelSU v3.3.1, Shizuku, Shark-en v2.6.1 and latest PadRemote APKs.", "用 USB 把平板连接到 Windows PC 并打开 USB 调试，然后在 PowerShell 中粘贴并运行下面这一行。若没有 ADB，会自动下载 Google 官方 platform-tools，确认已连接设备后下载并安装 KernelSU v3.3.1、Shizuku、Shark-en v2.6.1、最新 PadRemote 的 APK。", "タブレットを USB で Windows PC につなぎ USB デバッグをオンにしたら、PowerShell に下の1行を貼り付けて実行します。ADB がなければ Google 公式 platform-tools を自動で取得し、接続端末を確認してから KernelSU v3.3.1・Shizuku・Shark-en v2.6.1・最新 PadRemote の APK をダウンロードしてインストールします。", "Подключите планшет к ПК с Windows по USB, включите отладку по USB, затем вставьте в PowerShell эту одну строку и выполните её. Если ADB нет, скрипт скачает официальные platform-tools Google, проверит подключённое устройство и установит APK KernelSU v3.3.1, Shizuku, Shark-en v2.6.1 и последнего PadRemote.", "เชื่อมต่อแท็บเล็ตกับ PC Windows ด้วย USB เปิดการดีบัก USB แล้ววางคำสั่งหนึ่งบรรทัดด้านล่างใน PowerShell และรัน หากไม่มี ADB จะดาวน์โหลด platform-tools ทางการของ Google ให้อัตโนมัติ ตรวจสอบอุปกรณ์ที่เชื่อมต่อ แล้วดาวน์โหลดและติดตั้ง APK ของ KernelSU v3.3.1 · Shizuku · Shark-en v2.6.1 · PadRemote ล่าสุด");
    row("guide_ps_copy_btn", "명령어 복사", "Copy command", "复制命令", "コマンドをコピー", "Скопировать команду", "คัดลอกคำสั่ง");
    row("guide_ps_copied_toast", "PowerShell 명령어를 클립보드에 복사했어요.", "PowerShell command copied to the clipboard.", "已将 PowerShell 命令复制到剪贴板。", "PowerShell コマンドをクリップボードにコピーしました。", "Команда PowerShell скопирована в буфер обмена.", "คัดลอกคำสั่ง PowerShell ไปยังคลิปบอร์ดแล้ว");
    row("guide_ps_copied_cmd_toast", "CMD 명령어를 클립보드에 복사했어요. 명령 프롬프트(CMD) 창에 붙여넣고 Enter를 누르세요.", "CMD command copied to the clipboard. Paste it into the Command Prompt (CMD) window and press Enter.", "已将 CMD 命令复制到剪贴板。请粘贴到命令提示符（CMD）窗口并按 Enter。", "CMD コマンドをクリップボードにコピーしました。コマンド プロンプト（CMD）に貼り付けて Enter を押してください。", "Команда CMD скопирована в буфер обмена. Вставьте её в окно командной строки (CMD) и нажмите Enter.", "คัดลอกคำสั่ง CMD ไปยังคลิปบอร์ดแล้ว วางในหน้าต่าง Command Prompt (CMD) แล้วกด Enter");
    row("guide_ps_copy_failed", "클립보드에 복사하지 못했어요.", "Could not copy to the clipboard.", "无法复制到剪贴板。", "クリップボードにコピーできませんでした。", "Не удалось скопировать в буфер обмена.", "คัดลอกไปยังคลิปบอร์ดไม่สำเร็จ");
    row("guide_ps_honest", "Android 보안상 USB 디버깅 허용 팝업, Shizuku 시작, Shark-en [One-click root], KernelSU 슈퍼유저 허용은 반드시 태블릿에서 직접 눌러야 해요. 스크립트는 앱 설치와 확인을 거친 안전한 ADB 설정까지만 자동으로 해 줍니다.", "For Android security, the USB debugging allow popup, starting Shizuku, Shark-en [One-click root] and allowing KernelSU superuser must be tapped on the tablet yourself. The script only automates installing the apps and the safe ADB settings you confirm.", "出于 Android 安全限制，USB 调试允许弹窗、启动 Shizuku、Shark-en [One-click root]、允许 KernelSU 超级用户必须在平板上亲自点按。脚本只自动完成应用安装和你确认过的安全 ADB 设置。", "Android のセキュリティ上、USB デバッグ許可のポップアップ、Shizuku の開始、Shark-en [One-click root]、KernelSU スーパーユーザー許可は必ずタブレットで自分で押す必要があります。スクリプトはアプリのインストールと確認済みの安全な ADB 設定までを自動化します。", "Из-за безопасности Android окно разрешения отладки по USB, запуск Shizuku, Shark-en [One-click root] и разрешение суперпользователя KernelSU нужно нажимать на планшете самостоятельно. Скрипт автоматизирует только установку приложений и безопасные настройки ADB после подтверждения.", "ด้วยความปลอดภัยของ Android หน้าต่างอนุญาตการดีบัก USB การเริ่ม Shizuku การกด [One-click root] ใน Shark-en และการอนุญาตซูเปอร์ยูสเซอร์ของ KernelSU ต้องแตะบนแท็บเล็ตเอง สคริปต์ช่วยอัตโนมัติเพียงการติดตั้งแอปและการตั้งค่า ADB ที่ปลอดภัยหลังได้รับการยืนยัน");
    row("guide_ps_options", "옵션: -InstallPadFont (PadFont도 설치) · -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun (다운로드·설치 없이 계획만 출력)", "Options: -InstallPadFont (also install PadFont) · -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun (print the plan without downloading or installing)", "选项：-InstallPadFont（同时安装 PadFont）· -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun（只输出计划，不下载也不安装）", "オプション: -InstallPadFont（PadFont も導入）· -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun（ダウンロード・インストールせず計画だけ表示）", "Параметры: -InstallPadFont (также установить PadFont) · -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun (только показать план, без скачивания и установки)", "ตัวเลือก: -InstallPadFont (ติดตั้ง PadFont ด้วย) · -SkipKernelSU · -SkipShizuku · -SkipShark · -DryRun (แสดงแผนโดยไม่ดาวน์โหลดหรือติดตั้ง)");
    row("guide_ps_cmd_ps", "PowerShell 5.1+ (권장)", "PowerShell 5.1+ (recommended)", "PowerShell 5.1+（推荐）", "PowerShell 5.1+（推奨）", "PowerShell 5.1+ (рекомендуется)", "PowerShell 5.1+ (แนะนำ)");
    row("guide_ps_cmd_cmd", "Windows 명령 프롬프트 (CMD)", "Windows Command Prompt (CMD)", "Windows 命令提示符（CMD）", "Windows コマンド プロンプト (CMD)", "Командная строка Windows (CMD)", "พรอมต์คำสั่ง Windows (CMD)");
    row("guide_ps_autolang", "PC 표시 언어를 자동으로 감지해 한국어·English·中文·日本語·Русский·ไทย로 안내해요(그 외 언어는 English). 언어를 고정하려면: {1}", "The script detects your PC display language and speaks 한국어·English·中文·日本語·Русский·ไทย (any other language falls back to English). To force a language: {1}", "脚本会自动识别电脑显示语言并使用 한국어·English·中文·日本語·Русский·ไทย（其他语言回退为 English）。要固定语言：{1}", "PC の表示言語を自動判定し、한국어·English·中文·日本語·Русский·ไทย で案内します（それ以外は English）。言語を固定するには: {1}", "Скрипт сам определяет язык системы и говорит на 한국어·English·中文·日本語·Русский·ไทย (для остальных — English). Чтобы задать язык вручную: {1}", "สคริปต์ตรวจภาษาของ PC โดยอัตโนมัติและแสดงเป็น 한국어·English·中文·日本語·Русский·ไทย (ภาษาอื่นใช้ English) หากต้องการล็อกภาษา: {1}");
    row("guide_ps_summary", "마지막에는 ADB · 기기 연결 · Google 앱 · KernelSU v3.3.1 · Shizuku · Shark-en v2.6.1 · PadRemote · Google 어시스턴트 역할 · Breeno 비활성화 · 알림/배터리 상태를 PASS/FAIL/SKIP/UNKNOWN 표로 정리해 보여 줘요.", "At the end it prints a PASS/FAIL/SKIP/UNKNOWN table for ADB, device connection, Google app, KernelSU v3.3.1, Shizuku, Shark-en v2.6.1, PadRemote, Google assistant role, Breeno disabled, and notifications/battery.", "最后会以 PASS/FAIL/SKIP/UNKNOWN 表格汇总 ADB、设备连接、Google 应用、KernelSU v3.3.1、Shizuku、Shark-en v2.6.1、PadRemote、Google 助理角色、Breeno 停用、通知/电池状态。", "最後に ADB・端末接続・Google アプリ・KernelSU v3.3.1・Shizuku・Shark-en v2.6.1・PadRemote・Google アシスタントの役割・Breeno 無効化・通知/バッテリーの状態を PASS/FAIL/SKIP/UNKNOWN の表で表示します。", "В конце выводится таблица PASS/FAIL/SKIP/UNKNOWN по пунктам: ADB, подключение устройства, приложение Google, KernelSU v3.3.1, Shizuku, Shark-en v2.6.1, PadRemote, роль ассистента Google, Breeno отключён, уведомления/батарея.", "ตอนท้ายจะแสดงตาราง PASS/FAIL/SKIP/UNKNOWN ของ ADB · การเชื่อมต่ออุปกรณ์ · แอป Google · KernelSU v3.3.1 · Shizuku · Shark-en v2.6.1 · PadRemote · บทบาทผู้ช่วย Google · ปิดใช้งาน Breeno · การแจ้งเตือน/แบตเตอรี่");
    row("guide_ps_optional", "설치 뒤에는 확인을 거쳐 Google 어시스턴트 역할·화면 읽기, Breeno 비활성화(원할 때만), PadRemote 알림 권한·배터리 화이트리스트를 적용할 수 있어요. Google 앱이 없으면 태블릿에서 Play 스토어를 자동으로 열어 줍니다.", "After installing, with your confirmation it can set the Google assistant role and screen reading, disable Breeno (only if you want), and grant PadRemote notifications plus the battery whitelist. If the Google app is missing it opens the Play Store on the tablet for you.", "安装后经你确认，可以设置 Google 助理角色与屏幕读取、停用 Breeno（仅在你需要时）、授予 PadRemote 通知权限并加入电池白名单。若缺少 Google 应用，会自动在平板上打开 Play 商店。", "インストール後、確認のうえ Google アシスタントの役割と画面読み取り、Breeno の無効化（希望時のみ）、PadRemote の通知権限とバッテリー許可リストを適用できます。Google アプリがなければタブレットで Play ストアを自動で開きます。", "После установки, с вашего подтверждения, скрипт может задать роль ассистента Google и чтение экрана, отключить Breeno (только если нужно) и выдать PadRemote уведомления и белый список батареи. Если приложения Google нет, откроет Play Store на планшете.", "หลังติดตั้ง เมื่อได้รับการยืนยันจากคุณ จะตั้งบทบาทผู้ช่วย Google และการอ่านหน้าจอ ปิดใช้งาน Breeno (เฉพาะเมื่อต้องการ) และอนุญาตการแจ้งเตือนพร้อมไวต์ลิสต์แบตเตอรี่ให้ PadRemote หากไม่มีแอป Google จะเปิด Play Store บนแท็บเล็ตให้");
    row("guide_step1", "1  Shark-en v2.6.1로 임시 루팅(KernelSU v3.3.1)하고, KernelSU 알림에서 PadRemote의 su 요청을 허용하세요.", "1  Temporarily root with Shark-en v2.6.1 (KernelSU v3.3.1) and allow PadRemote's su request in the KernelSU notification.", "1  用 Shark-en v2.6.1 临时 root（KernelSU v3.3.1），并在 KernelSU 通知中允许 PadRemote 的 su 请求。", "1  Shark-en v2.6.1 で一時 root（KernelSU v3.3.1）し、KernelSU の通知で PadRemote の su リクエストを許可してください。", "1  Получите временный root через Shark-en v2.6.1 (KernelSU v3.3.1) и разрешите запрос su для PadRemote в уведомлении KernelSU.", "1  ทำ root ชั่วคราวด้วย Shark-en v2.6.1 (KernelSU v3.3.1) และอนุญาตคำขอ su ของ PadRemote ในการแจ้งเตือน KernelSU");
    row("guide_step2", "2  SETUP에서 [Google 기본 어시스턴트로 설정]과 [화면 읽기 켜기]를 누르세요. 감시를 쓸 거면 [Breeno 비활성화]도 누릅니다(초기값은 자동 백업).", "2  In SETUP, tap [Set Google as default assistant] and [Turn on screen reading]. If you will use the watcher, also tap [Disable Breeno] (original values are backed up automatically).", "2  在 SETUP 中点按[设为默认 Google 助理]和[开启屏幕读取]。若要使用监视，也请点按[停用 Breeno]（初始值会自动备份）。", "2  SETUP で [Google をデフォルトのアシスタントに設定] と [画面読み取りをオン] を押します。監視を使う場合は [Breeno を無効にする] も押します（初期値は自動バックアップ）。", "2  В SETUP нажмите [Назначить Google ассистентом] и [Включить чтение экрана]. Если будете пользоваться наблюдением, нажмите также [Отключить Breeno] (исходные значения сохраняются автоматически).", "2  ใน SETUP กด [ตั้ง Google เป็นผู้ช่วยเริ่มต้น] และ [เปิดการอ่านหน้าจอ] หากจะใช้ตัวเฝ้าดู ให้กด [ปิดใช้งาน Breeno] ด้วย (ค่าเดิมจะสำรองอัตโนมัติ)");
    row("guide_step3", "3  TRIGGERS에서 두 버튼을 테스트하고, 알림 패널 편집에서 '서클 투 서치 (CTS)'·'제미나이' 타일을 추가하세요.", "3  Test both buttons in TRIGGERS, then add the 'Circle to Search (CTS)' and 'Gemini' tiles in the notification panel edit screen.", "3  在 TRIGGERS 中测试两个按钮，并在通知栏编辑中添加“即圈即搜 (CTS)”和“Gemini”磁贴。", "3  TRIGGERS で2つのボタンをテストし、通知パネルの編集で「かこって検索 (CTS)」・「Gemini」タイルを追加してください。", "3  Проверьте обе кнопки в TRIGGERS и добавьте плитки «Поиск по обводке (CTS)» и «Gemini» в редактировании панели уведомлений.", "3  ทดสอบปุ่มทั้งสองใน TRIGGERS แล้วเพิ่มไทล์ 'Circle to Search (CTS)' และ 'Gemini' ในการแก้ไขแผงการแจ้งเตือน");
    row("guide_limit_title", "정직한 한계", "Honest limits", "诚实的限制", "正直な限界", "Честные ограничения", "ข้อจำกัดตามจริง");
    row("guide_limit_body", "하단 제스처 바 길게 누르기·전원 버튼 하드웨어 가로채기는 Vector 훅 없이는 OS가 막아 두었으며, 빠른 설정 타일·원탭·Breeno 로그 감시로 안전하게 대체합니다.", "The OS blocks intercepting the bottom gesture bar and the hardware power button without Vector hooks, so PadRemote safely replaces them with Quick Settings tiles, one-tap launch and the Breeno log watcher.", "没有 Vector 钩子时，系统会阻止拦截底部手势栏和电源键硬件，因此用快捷设置磁贴、一键启动和 Breeno 日志监视安全替代。", "Vector フックなしでは下部ジェスチャーバー長押し・電源ボタンのハードウェア横取りは OS が塞いでいるため、クイック設定タイル・ワンタップ・Breeno ログ監視で安全に代替します。", "ОС не даёт перехватывать долгое нажатие нижней панели жестов и аппаратную кнопку питания без хуков Vector, поэтому PadRemote безопасно заменяет их плитками, запуском в одно касание и наблюдением за журналом Breeno.", "ระบบไม่อนุญาตให้ดักจับการกดแถบ gesture ด้านล่างค้างและปุ่มเปิดปิดฮาร์ดแวร์หากไม่มีฮุก Vector จึงใช้ไทล์การตั้งค่าด่วน การแตะครั้งเดียว และตัวเฝ้าดูบันทึก Breeno แทนอย่างปลอดภัย");
    row("guide_preverify_title", "실기기 검증 완료 (OPD2515 · ColorOS 17)", "Verified on a real device (OPD2515 · ColorOS 17)", "已在实机验证（OPD2515 · ColorOS 17）", "実機検証済み（OPD2515 · ColorOS 17）", "Проверено на реальном устройстве (OPD2515 · ColorOS 17)", "ยืนยันบนอุปกรณ์จริงแล้ว (OPD2515 · ColorOS 17)");
    row("guide_preverify_body", "OPD2515 · ColorOS 17 실기기에서 전원 버튼 길게 누르기(제미나이)와 하단 바 길게 누르기(서클 투 서치) 모두 성공 확인했어요. 그때 확인된 필수 팁 2가지를 아래 GUIDE 섹션에 추가했습니다.", "On an OPD2515 · ColorOS 17 device, both the power-button long press (Gemini) and the bottom-bar long press (Circle to Search) were confirmed working. The two must-know tips found during that test are added to the GUIDE sections below.", "在 OPD2515 · ColorOS 17 实机上已确认长按电源键（Gemini）与长按底部导航栏（即圈即搜）均可成功运行。测试中确认的两条必备提示已加入下方 GUIDE 内容。", "OPD2515 · ColorOS 17 の実機で、電源ボタン長押し（Gemini）と下部バー長押し（かこって検索）の両方が成功することを確認しました。そのときに分かった必須ヒント 2 つを下の GUIDE に追加しています。", "На устройстве OPD2515 · ColorOS 17 подтверждена работа и долгого нажатия кнопки питания (Gemini), и долгого нажатия нижней панели (поиск по обводке). Два обязательных совета из этой проверки добавлены в раздел GUIDE ниже.", "บนอุปกรณ์ OPD2515 · ColorOS 17 ยืนยันแล้วว่าทั้งการกดปุ่มเปิดปิดค้าง (Gemini) และการกดแถบด้านล่างค้าง (Circle to Search) ทำงานสำเร็จ เคล็ดลับจำเป็น 2 ข้อที่พบระหว่างทดสอบได้เพิ่มไว้ในส่วน GUIDE ด้านล่างแล้ว");
    row("guide_notes_title", "알아두면 좋은 점", "Good to know", "值得了解", "知っておくと便利なこと", "Полезно знать", "เรื่องน่ารู้");
    row("guide_notes_1", "• 직접 호출은 su로 app_process(helper dex)를 실행해 시스템 voiceinteraction 서비스에 showSessionFromSession을 요청해요. Xposed·Vector·Zygisk·런처 훅은 전혀 쓰지 않아요.", "• The direct call runs app_process (helper dex) via su and asks the system voiceinteraction service for showSessionFromSession. No Xposed, Vector, Zygisk or launcher hooks at all.", "• 直接调用通过 su 运行 app_process（helper dex），向系统 voiceinteraction 服务请求 showSessionFromSession。完全不使用 Xposed、Vector、Zygisk 或桌面钩子。", "• 直接呼び出しは su で app_process（helper dex）を実行し、システムの voiceinteraction サービスに showSessionFromSession を要求します。Xposed・Vector・Zygisk・ランチャーフックは一切使いません。", "• Прямой вызов запускает app_process (helper dex) через su и запрашивает showSessionFromSession у системного сервиса voiceinteraction. Xposed, Vector, Zygisk и хуки лаунчера не используются вовсе.", "• การเรียกโดยตรงรัน app_process (helper dex) ผ่าน su และขอ showSessionFromSession จากบริการ voiceinteraction ของระบบ ไม่ใช้ Xposed, Vector, Zygisk หรือฮุกตัวเรียกใช้เลย");
    row("guide_notes_2", "• 직접 호출이 거부되면 CTS는 Google 핸드오프 → ASSIST → Google 검색, 제미나이는 Google 음성 검색 → ASSIST → Gemini 앱 → Google 검색 순서로 대체해요.", "• If the direct call is refused, CTS falls back in order: Google handoff → ASSIST → Google search; Gemini: Google voice search → ASSIST → Gemini app → Google search.", "• 直接调用被拒绝时，CTS 依次替代为 Google 交接 → ASSIST → Google 搜索；Gemini 依次为 Google 语音搜索 → ASSIST → Gemini 应用 → Google 搜索。", "• 直接呼び出しが拒否された場合、CTS は Google ハンドオフ → ASSIST → Google 検索、Gemini は Google 音声検索 → ASSIST → Gemini アプリ → Google 検索の順に代替します。", "• Если прямой вызов отклонён, CTS переходит по порядку: Google handoff → ASSIST → поиск Google; Gemini: голосовой поиск Google → ASSIST → приложение Gemini → поиск Google.", "• หากการเรียกโดยตรงถูกปฏิเสธ CTS จะลองตามลำดับ Google handoff → ASSIST → ค้นหา Google ส่วน Gemini คือ ค้นหาด้วยเสียง Google → ASSIST → แอป Gemini → ค้นหา Google");
    row("guide_notes_3", "• Lens·Search Live 딥링크는 이 ROM에서 스스로 닫혀 대체 경로에서 뺐어요(참고 앱 실기기 관찰).", "• Lens and Search Live deep links close themselves on this ROM, so they were left out of the fallbacks (observed on-device in the reference app).", "• Lens 和 Search Live 深度链接在此 ROM 上会自动关闭，已从替代路径中移除（参考应用实机观察）。", "• Lens・Search Live のディープリンクはこの ROM で勝手に閉じるため、代替経路から外しました（参考アプリの実機観察）。", "• Диплинки Lens и Search Live сами закрываются на этой ROM, поэтому исключены из запасных маршрутов (наблюдение эталонного приложения на устройстве).", "• ดีปลิงก์ Lens และ Search Live ปิดตัวเองบน ROM นี้ จึงตัดออกจากเส้นทางสำรอง (จากการสังเกตแอปอ้างอิงบนอุปกรณ์)");
    row("guide_notes_4", "• 작업 파일은 /data/adb/padremote/ 에만 저장돼요: padremote.sh, trigger-helper.dex, backup.env, watch.pid.", "• Working files are stored only in /data/adb/padremote/: padremote.sh, trigger-helper.dex, backup.env, watch.pid.", "• 工作文件仅保存在 /data/adb/padremote/：padremote.sh、trigger-helper.dex、backup.env、watch.pid。", "• 作業ファイルは /data/adb/padremote/ にのみ保存されます: padremote.sh, trigger-helper.dex, backup.env, watch.pid。", "• Рабочие файлы хранятся только в /data/adb/padremote/: padremote.sh, trigger-helper.dex, backup.env, watch.pid.", "• ไฟล์ทำงานถูกเก็บไว้ที่ /data/adb/padremote/ เท่านั้น: padremote.sh, trigger-helper.dex, backup.env, watch.pid");
    row("guide_notes_5", "• OpdCTS 등 다른 감시 앱과 동시에 켜면 같은 동작이 두 번 실행될 수 있어요.", "• Running alongside another watcher app such as OpdCTS can trigger the same action twice.", "• 与 OpdCTS 等其他监视应用同时开启时，可能同一操作会执行两次。", "• OpdCTS など他の監視アプリと同時にオンにすると、同じ動作が二重に実行されることがあります。", "• При одновременной работе с другими приложениями-наблюдателями (например, OpdCTS) одно действие может выполниться дважды.", "• หากเปิดพร้อมแอปเฝ้าดูอื่น เช่น OpdCTS การทำงานเดียวกันอาจถูกเรียกสองครั้ง");
    row("guide_notes_6", "• /system 파티션은 수정하지 않아요. 완전 재부팅하면 임시 루팅과 함께 su 기능이 모두 풀려요.", "• The /system partition is never modified. A full reboot removes temporary root and all su functions.", "• 不修改 /system 分区。完全重启后，临时 root 和所有 su 功能都会解除。", "• /system パーティションは変更しません。完全再起動すると一時 root とともに su 機能がすべて解除されます。", "• Раздел /system не изменяется. Полная перезагрузка снимает временный root и все функции su.", "• ไม่แก้ไขพาร์ทิชัน /system การรีบูตเต็มรูปแบบจะยกเลิก root ชั่วคราวและฟังก์ชัน su ทั้งหมด");

    // ---- errors / sources ----
    row("error_need_root", "임시 루팅(su)을 허용해야 실행할 수 있어요.", "Allow temporary root (su) to run this.", "需要允许临时 root（su）才能执行。", "実行するには一時 root（su）を許可してください。", "Разрешите временный root (su), чтобы выполнить.", "ต้องอนุญาต root ชั่วคราว (su) จึงจะทำงานได้");
    row("error_run_failed", "실행 중 오류: {1}", "Error while running: {1}", "运行中出错：{1}", "実行中のエラー: {1}", "Ошибка при выполнении: {1}", "เกิดข้อผิดพลาดระหว่างทำงาน: {1}");
    row("error_watch_stop_failed", "감시를 끄는 중 오류: {1}", "Error turning off the watcher: {1}", "关闭监视时出错：{1}", "監視をオフにする際のエラー: {1}", "Ошибка при отключении наблюдения: {1}", "เกิดข้อผิดพลาดขณะปิดตัวเฝ้าดู: {1}");
    row("error_watch_need_root", "임시 루팅(su)을 허용해야 감시를 켤 수 있어요.", "Allow temporary root (su) to turn on the watcher.", "需要允许临时 root（su）才能开启监视。", "監視をオンにするには一時 root（su）を許可してください。", "Разрешите временный root (su), чтобы включить наблюдение.", "ต้องอนุญาต root ชั่วคราว (su) จึงจะเปิดตัวเฝ้าดูได้");
    row("error_watch_need_google", "Google 앱을 먼저 사용 설정해야 감시를 켤 수 있어요.", "Enable the Google app first to turn on the watcher.", "请先启用 Google 应用才能开启监视。", "監視をオンにするには先に Google アプリを有効にしてください。", "Сначала включите приложение Google, чтобы включить наблюдение.", "ต้องเปิดใช้งานแอป Google ก่อนจึงจะเปิดตัวเฝ้าดูได้");
    row("notif_missing_watch_warning", "알림 권한이 없으면 감시 알림이 보이지 않을 수 있어요. 감시는 계속 실행할 수 있습니다.", "Without notification permission, the watcher notification may not appear. The watcher can still keep running.", "没有通知权限时，可能看不到监视通知。监视仍可继续运行。", "通知の権限がないと監視通知が表示されないことがあります。監視は引き続き実行できます。", "Без разрешения на уведомления уведомление наблюдения может не показываться. Наблюдение всё равно может работать.", "หากไม่มีสิทธิ์การแจ้งเตือน การแจ้งเตือนตัวเฝ้าดูอาจไม่แสดง ตัวเฝ้าดูยังทำงานต่อได้");
    row("error_watch_start_failed", "감시 서비스를 시작하지 못했어요: {1}", "Could not start the watcher service: {1}", "无法启动监视服务：{1}", "監視サービスを開始できませんでした: {1}", "Не удалось запустить службу наблюдения: {1}", "เริ่มบริการตัวเฝ้าดูไม่สำเร็จ: {1}");
    row("source_app", "앱", "App", "应用", "アプリ", "Приложение", "แอป");
    row("source_watch", "감시", "Watcher", "监视", "監視", "Наблюдение", "ตัวเฝ้าดู");
    row("source_tile", "타일", "Tile", "磁贴", "タイル", "Плитка", "ไทล์");

    // ---- trigger plan / runner ----
    row("step_direct_cts", "Google 음성 세션 직접 호출 (CTS)", "Direct Google voice session call (CTS)", "直接调用 Google 语音会话（CTS）", "Google 音声セッションを直接呼び出し (CTS)", "Прямой вызов голосовой сессии Google (CTS)", "เรียกเซสชันเสียง Google โดยตรง (CTS)");
    row("step_direct_gemini", "Google 음성 세션 직접 호출 (제미나이)", "Direct Google voice session call (Gemini)", "直接调用 Google 语音会话（Gemini）", "Google 音声セッションを直接呼び出し (Gemini)", "Прямой вызов голосовой сессии Google (Gemini)", "เรียกเซสชันเสียง Google โดยตรง (Gemini)");
    row("step_handoff", "Google 핸드오프 액티비티", "Google handoff activity", "Google 交接 Activity", "Google ハンドオフアクティビティ", "Активность Google handoff", "Activity Google handoff");
    row("step_assist", "시스템 어시스턴트(ASSIST)", "System assistant (ASSIST)", "系统助理（ASSIST）", "システムアシスタント (ASSIST)", "Системный ассистент (ASSIST)", "ผู้ช่วยระบบ (ASSIST)");
    row("step_voice", "Google 음성 검색", "Google voice search", "Google 语音搜索", "Google 音声検索", "Голосовой поиск Google", "ค้นหาด้วยเสียง Google");
    row("step_bard", "Gemini 앱", "Gemini app", "Gemini 应用", "Gemini アプリ", "Приложение Gemini", "แอป Gemini");
    row("step_search", "Google 검색", "Google search", "Google 搜索", "Google 検索", "Поиск Google", "ค้นหา Google");
    row("warm_label_gemini", "상주 헬퍼 직접 호출 (제미나이)", "Resident helper direct call (Gemini)", "常驻助手直接调用（Gemini）", "常駐ヘルパー直接呼び出し (Gemini)", "Прямой вызов через постоянный помощник (Gemini)", "เรียกผ่านตัวช่วยที่ทำงานอยู่โดยตรง (Gemini)");
    row("warm_label_cts", "상주 헬퍼 직접 호출 (CTS)", "Resident helper direct call (CTS)", "常驻助手直接调用（CTS）", "常駐ヘルパー直接呼び出し (CTS)", "Прямой вызов через постоянный помощник (CTS)", "เรียกผ่านตัวช่วยที่ทำงานอยู่โดยตรง (CTS)");
    row("route_warm", "빠른 호출", "Fast call", "快速调用", "高速呼び出し", "Быстрый вызов", "การเรียกเร็ว");
    row("route_direct", "기본 호출", "Direct call", "直接调用", "通常呼び出し", "Прямой вызов", "การเรียกปกติ");
    row("route_fallback", "폴백", "Fallback", "后备", "フォールバック", "Резервный", "สำรอง");
    row("kind_gemini", "제미나이", "Gemini", "Gemini", "Gemini", "Gemini", "Gemini");
    row("kind_cts", "서클 투 서치", "Circle to Search", "即圈即搜", "かこって検索", "Поиск по обводке", "Circle to Search");
    row("outcome_ok", "{1} 호출 완료 · {2}ms", "{1} call complete · {2}ms", "{1} 调用完成 · {2}ms", "{1} 呼び出し完了 · {2}ms", "{1}: вызов выполнен · {2}ms", "เรียก {1} สำเร็จ · {2}ms");
    row("outcome_ok_path", "{1} 호출 완료 · {2}ms ({3})", "{1} call complete · {2}ms ({3})", "{1} 调用完成 · {2}ms（{3}）", "{1} 呼び出し完了 · {2}ms ({3})", "{1}: вызов выполнен · {2}ms ({3})", "เรียก {1} สำเร็จ · {2}ms ({3})");
    row("outcome_fail_ms", "{1} 호출 실패 · {2}ms", "{1} call failed · {2}ms", "{1} 调用失败 · {2}ms", "{1} 呼び出し失敗 · {2}ms", "{1}: вызов не удался · {2}ms", "เรียก {1} ไม่สำเร็จ · {2}ms");
    row("outcome_fail", "{1} 실행 실패", "{1} failed to run", "{1} 运行失败", "{1} の実行に失敗", "{1}: не удалось запустить", "เรียกใช้ {1} ไม่สำเร็จ");
    row("tr_screen_off", "화면이 꺼져 있어 실행하지 않았어요.", "The screen is off, so nothing was run.", "屏幕已关闭，未运行。", "画面がオフのため実行しませんでした。", "Экран выключен, запуск не выполнен.", "หน้าจอปิดอยู่ จึงไม่ได้ทำงาน");
    row("tr_locked", "잠금을 해제한 뒤 다시 눌러 주세요.", "Unlock the device and tap again.", "请解锁后再次点按。", "ロックを解除してからもう一度押してください。", "Разблокируйте устройство и нажмите снова.", "ปลดล็อกแล้วแตะอีกครั้ง");
    row("toast_ok", "{1} 요청을 전달했어요 · {2} · {3}ms", "{1} request delivered · {2} · {3}ms", "{1} 请求已送达 · {2} · {3}ms", "{1} リクエストを送信しました · {2} · {3}ms", "{1}: запрос отправлен · {2} · {3}ms", "ส่งคำขอ {1} แล้ว · {2} · {3}ms");
    row("toast_ok_path", "{1} 요청을 전달했어요 · {2} · {3}ms ({4})", "{1} request delivered · {2} · {3}ms ({4})", "{1} 请求已送达 · {2} · {3}ms（{4}）", "{1} リクエストを送信しました · {2} · {3}ms ({4})", "{1}: запрос отправлен · {2} · {3}ms ({4})", "ส่งคำขอ {1} แล้ว · {2} · {3}ms ({4})");
    row("tr_not_run", "실행하지 못했어요.", "Could not run.", "未能运行。", "実行できませんでした。", "Не удалось выполнить.", "ไม่สามารถทำงานได้");
    row("toast_fail", "{1} 실행 실패 · {2}", "{1} failed to run · {2}", "{1} 运行失败 · {2}", "{1} の実行に失敗 · {2}", "{1}: не удалось запустить · {2}", "เรียกใช้ {1} ไม่สำเร็จ · {2}");

    // ---- WatcherService notifications ----
    row("watch_channel_name", "PadRemote 감시", "PadRemote watch", "PadRemote 监视", "PadRemote 監視", "Наблюдение PadRemote", "ตัวเฝ้าดู PadRemote");
    row("watch_channel_desc", "Breeno·전원 버튼 로그 감시 상태", "Breeno and power-button log watcher status", "Breeno 与电源键日志监视状态", "Breeno・電源ボタンのログ監視状態", "Состояние наблюдения за журналом Breeno и кнопки питания", "สถานะตัวเฝ้าดูบันทึก Breeno และปุ่มเปิดปิด");
    row("watch_preparing", "Breeno 로그 감시 준비 중…", "Preparing Breeno log watcher…", "正在准备 Breeno 日志监视…", "Breeno ログ監視を準備中…", "Подготовка наблюдения за журналом Breeno…", "กำลังเตรียมตัวเฝ้าดูบันทึก Breeno…");
    row("watch_err_su", "su 실행 실패: {1}", "su launch failed: {1}", "su 运行失败：{1}", "su の実行に失敗: {1}", "Ошибка запуска su: {1}", "เรียกใช้ su ไม่สำเร็จ: {1}");
    row("watch_err_process", "감시 처리 오류: {1}", "Watcher processing error: {1}", "监视处理出错：{1}", "監視処理のエラー: {1}", "Ошибка обработки наблюдения: {1}", "เกิดข้อผิดพลาดในการประมวลผลตัวเฝ้าดู: {1}");
    row("watch_event_bar", "하단 바 길게 누르기 감지 → 서클 투 서치", "Bottom-bar long press detected → Circle to Search", "检测到长按底部导航栏 → 即圈即搜", "下部バー長押しを検知 → かこって検索", "Обнаружено долгое нажатие нижней панели → Поиск по обводке", "ตรวจพบการกดแถบด้านล่างค้าง → Circle to Search");
    row("watch_event_home", "홈 버튼 길게 누르기 감지 → 서클 투 서치", "Home button long press detected → Circle to Search", "检测到长按主页键 → 即圈即搜", "ホームボタン長押しを検知 → かこって検索", "Обнаружено долгое нажатие кнопки «Домой» → Поиск по обводке", "ตรวจพบการกดปุ่ม Home ค้าง → Circle to Search");
    row("watch_event_power", "전원 버튼 길게 누르기 감지 → 제미나이", "Power-button long press detected → Gemini", "检测到长按电源键 → Gemini", "電源ボタン長押しを検知 → Gemini", "Обнаружено долгое нажатие кнопки питания → Gemini", "ตรวจพบการกดปุ่มเปิดปิดค้าง → Gemini");
    row("watch_event_google_died", "최근 앱 정리로 Google 종료 감지 (실행하지 않음)", "Google stopped by recents cleanup detected (not launched)", "检测到最近任务清理导致 Google 结束（不运行）", "最近のアプリ整理で Google の終了を検知（実行しない）", "Обнаружено завершение Google при очистке недавних (не запускается)", "ตรวจพบ Google หยุดลงจากการล้างแอปล่าสุด (ไม่เรียกใช้)");
    row("watch_notif_idle", "하단 바 → CTS · 전원 버튼 길게 → 제미나이", "Bottom bar → CTS · Power long press → Gemini", "底部导航栏 → CTS · 长按电源键 → Gemini", "下部バー → CTS · 電源ボタン長押し → Gemini", "Нижняя панель → CTS · Долгое нажатие питания → Gemini", "แถบด้านล่าง → CTS · กดปุ่มเปิดปิดค้าง → Gemini");
    row("watch_notif_last", "마지막: {1}", "Last: {1}", "上次：{1}", "最後: {1}", "Последнее: {1}", "ล่าสุด: {1}");
    row("watch_notif_title", "PadRemote Breeno 로그 감시", "PadRemote Breeno log watcher", "PadRemote Breeno 日志监视", "PadRemote Breeno ログ監視", "PadRemote — наблюдение за журналом Breeno", "ตัวเฝ้าดูบันทึก Breeno ของ PadRemote");
    row("watch_notif_stop", "끄기", "Stop", "停止", "停止", "Выкл.", "ปิด");
    row("watch_finished", "감시가 종료됐어요.", "The watcher stopped.", "监视已结束。", "監視が終了しました。", "Наблюдение завершено.", "ตัวเฝ้าดูหยุดแล้ว");
    row("watch_finished_err", "감시가 종료됐어요 · {1}", "The watcher stopped · {1}", "监视已结束 · {1}", "監視が終了しました · {1}", "Наблюдение завершено · {1}", "ตัวเฝ้าดูหยุดแล้ว · {1}");
    row("watch_reconnecting_title", "감시 연결이 끊겨 자동으로 다시 연결하는 중이에요", "The watcher connection dropped — reconnecting automatically", "监视连接已断开，正在自动重新连接", "監視の接続が切れたため、自動で再接続しています", "Соединение наблюдения прервалось — автоматическое переподключение", "การเชื่อมต่อตัวเฝ้าดูขาดแล้ว กำลังเชื่อมต่อใหม่อัตโนมัติ");
    row("watch_reconnecting_body", "{1}회차 재시도 · 약 {2}초 후 다시 연결해요. 마지막 원인: {3}", "Retry {1} · reconnecting in about {2}s. Last reason: {3}", "第 {1} 次重试 · 约 {2} 秒后重新连接。上次原因：{3}", "再試行 {1} 回目 · 約 {2} 秒後に再接続します。最後の原因: {3}", "Попытка {1} · повторное подключение примерно через {2} с. Последняя причина: {3}", "ลองใหม่ครั้งที่ {1} · อีกประมาณ {2} วินาทีจะเชื่อมต่อใหม่ สาเหตุล่าสุด: {3}");
    row("watch_notif_reconnecting", "연결이 끊겨 다시 연결 중… ({1}회차)", "Connection dropped — reconnecting… (attempt {1})", "连接断开，正在重新连接…（第 {1} 次）", "接続が切れました — 再接続中…（{1}回目）", "Соединение прервано — переподключение… (попытка {1})", "การเชื่อมต่อขาด — กำลังเชื่อมต่อใหม่… (ครั้งที่ {1})");
    row("watch_reason_error", "{1}", "{1}", "{1}", "{1}", "{1}", "{1}");
    row("watch_reason_exit", "logcat 종료 (코드 {1})", "logcat exited (code {1})", "logcat 已退出（代码 {1}）", "logcat が終了（コード {1}）", "logcat завершён (код {1})", "logcat ออกแล้ว (โค้ด {1})");
    row("watch_reason_eof", "로그 스트림이 닫힘", "log stream closed", "日志流已关闭", "ログストリームが閉じられました", "Поток журнала закрыт", "สตรีมบันทึกถูกปิด");
    row("watch_reason_stalled", "감시 연결이 멈춰 있어 다시 연결", "watcher connection stalled — reconnecting", "监视连接停滞，正在重新连接", "監視接続が停止しているため再接続", "Соединение наблюдения зависло — переподключение", "การเชื่อมต่อตัวเฝ้าดูค้างอยู่ — กำลังเชื่อมต่อใหม่");
    row("watch_reason_unknown", "알 수 없음", "Unknown", "未知", "不明", "Неизвестно", "ไม่ทราบสาเหตุ");
    row("sc_watch_reconnecting_title", "감시가 자동으로 다시 연결하는 중이에요", "The watcher is reconnecting automatically", "监视正在自动重新连接", "監視が自動で再接続しています", "Наблюдение автоматически переподключается", "ตัวเฝ้าดูกำลังเชื่อมต่อใหม่อัตโนมัติ");
    row("sc_watch_reconnecting_msg", "Breeno 로그 감시 연결이 끊겨 자동으로 계속 다시 시도해요. 화면이 켜져 있으면 잠시 뒤 다시 연결돼요. 계속 안 되면 TRIGGERS에서 감시를 껐다 켜 보세요.", "The Breeno log watcher connection dropped and it keeps retrying automatically. With the screen on it reconnects shortly. If it keeps failing, turn the watcher off and on in TRIGGERS.", "Breeno 日志监视连接已断开，正在自动不断重试。屏幕开启时会很快重新连接。若仍无法连接，请在 TRIGGERS 中关闭再开启监视。", "Breeno ログ監視の接続が切れ、自動で再試行を続けています。画面がオンならまもなく再接続します。改善しない場合は TRIGGERS で監視をオフにしてからオンにしてください。", "Соединение наблюдения за журналом Breeno прервалось, и оно автоматически повторяет попытки. При включённом экране подключится вскоре. Если не помогает, выключите и снова включите наблюдение в TRIGGERS.", "การเชื่อมต่อตัวเฝ้าดูบันทึก Breeno ขาดและกำลังลองใหม่โดยอัตโนมัติ เมื่อหน้าจอเปิดจะเชื่อมต่อใหม่ในไม่ช้า หากยังไม่ได้ให้ปิดแล้วเปิดตัวเฝ้าดูใน TRIGGERS");

    // ---- Quick Settings tile ----
    row("tile_subtitle", "누르면 실행", "Tap to run", "点按运行", "タップで実行", "Нажмите для запуска", "แตะเพื่อทำงาน");
    row("tile_label_cts", "서클 투 서치 (CTS)", "Circle to Search (CTS)", "即圈即搜 (CTS)", "かこって検索 (CTS)", "Поиск по обводке (CTS)", "Circle to Search (CTS)");
    row("tile_label_gemini", "제미나이", "Gemini", "Gemini", "Gemini", "Gemini", "Gemini");

    // ---- CtsRepository / RootRunner details ----
    row("repo_err_no_script", "APK에 padremote.sh가 없어요.", "padremote.sh is missing from the APK.", "APK 中没有 padremote.sh。", "APK に padremote.sh がありません。", "В APK отсутствует padremote.sh.", "ไม่มี padremote.sh ใน APK");
    row("repo_err_no_dex", "APK에 trigger-helper.dex가 없어요.", "trigger-helper.dex is missing from the APK.", "APK 中没有 trigger-helper.dex。", "APK に trigger-helper.dex がありません。", "В APK отсутствует trigger-helper.dex.", "ไม่มี trigger-helper.dex ใน APK");
    row("repo_err_deploy", "준비 파일 배포 실패: {1}", "Failed to deploy support files: {1}", "部署准备文件失败：{1}", "準備ファイルの配布に失敗: {1}", "Не удалось развернуть файлы: {1}", "ติดตั้งไฟล์เตรียมการไม่สำเร็จ: {1}");
    row("repo_su_read_hint", "su 권한을 허용하면 상태를 읽을 수 있어요.", "Allow su permission to read the status.", "允许 su 权限后即可读取状态。", "su の権限を許可すると状態を読み取れます。", "Разрешите su, чтобы прочитать состояние.", "อนุญาตสิทธิ์ su เพื่ออ่านสถานะ");
    row("repo_backup_kept", "기존 백업 유지", "Kept existing backup", "保留现有备份", "既存のバックアップを維持", "Существующая резервная копия сохранена", "เก็บสำรองเดิมไว้");
    row("repo_backup_failed", "초기값 백업에 실패했어요: {1}", "Failed to back up original values: {1}", "备份初始值失败：{1}", "初期値のバックアップに失敗: {1}", "Не удалось сохранить исходные значения: {1}", "สำรองค่าเดิมไม่สำเร็จ: {1}");
    row("repo_backup_saved", "초기값 백업 저장", "Saved original values", "已保存初始值", "初期値を保存しました", "Исходные значения сохранены", "บันทึกค่าเดิมแล้ว");
    row("repo_google_missing", "Google 앱(com.google.android.googlequicksearchbox)이 설치되어 있지 않아요.", "The Google app (com.google.android.googlequicksearchbox) is not installed.", "未安装 Google 应用（com.google.android.googlequicksearchbox）。", "Google アプリ (com.google.android.googlequicksearchbox) がインストールされていません。", "Приложение Google (com.google.android.googlequicksearchbox) не установлено.", "ยังไม่ได้ติดตั้งแอป Google (com.google.android.googlequicksearchbox)");
    row("repo_google_enable_failed", "Google 앱 사용 설정 실패: {1}", "Failed to enable the Google app: {1}", "启用 Google 应用失败：{1}", "Google アプリの有効化に失敗: {1}", "Не удалось включить приложение Google: {1}", "เปิดใช้งานแอป Google ไม่สำเร็จ: {1}");
    row("repo_google_enable_verify_failed", "Google 앱을 사용 설정했지만 상태 확인에 실패했어요.", "Enabled the Google app, but could not verify its state.", "已启用 Google 应用，但无法确认状态。", "Google アプリを有効にしましたが、状態を確認できませんでした。", "Приложение Google включено, но проверить состояние не удалось.", "เปิดใช้งานแอป Google แล้วแต่ตรวจสอบสถานะไม่สำเร็จ");
    row("repo_google_enabled", "Google 앱을 사용 설정했어요.", "Enabled the Google app.", "已启用 Google 应用。", "Google アプリを有効にしました。", "Приложение Google включено.", "เปิดใช้งานแอป Google แล้ว");
    row("repo_google_not_usable", "Google 앱이 설치되어 있지 않거나 사용 중지 상태예요.", "The Google app is not installed or is disabled.", "Google 应用未安装或已停用。", "Google アプリがインストールされていないか無効です。", "Приложение Google не установлено или отключено.", "แอป Google ยังไม่ได้ติดตั้งหรือถูกปิดใช้งาน");
    row("repo_setting_failed", "설정 실패: {1}", "Setting failed: {1}", "设置失败：{1}", "設定に失敗: {1}", "Не удалось изменить настройку: {1}", "ตั้งค่าไม่สำเร็จ: {1}");
    row("repo_assistant_verify_failed", "설정을 썼지만 다시 읽은 값이 Google이 아니에요. 다시 시도해 주세요.", "Wrote the setting, but readback is not Google. Please try again.", "已写入设置，但读取结果不是 Google。请重试。", "設定を書き込みましたが、読み戻した値が Google ではありません。再試行してください。", "Настройка записана, но при чтении значение не Google. Повторите попытку.", "เขียนการตั้งค่าแล้วแต่ค่าที่อ่านกลับไม่ใช่ Google โปรดลองอีกครั้ง");
    row("repo_assistant_set", "Google을 기본 디지털 어시스턴트로 설정했어요.", "Set Google as the default digital assistant.", "已将 Google 设为默认数字助理。", "Google をデフォルトのデジタルアシスタントに設定しました。", "Google назначен ассистентом по умолчанию.", "ตั้ง Google เป็นผู้ช่วยดิจิทัลเริ่มต้นแล้ว");
    row("repo_setting_mismatch", "설정을 썼지만 다시 읽은 값이 기대와 달라요. 다시 시도해 주세요.", "Wrote the setting, but readback differs from expected. Please try again.", "已写入设置，但读取结果与预期不符。请重试。", "設定を書き込みましたが、読み戻した値が期待と異なります。再試行してください。", "Настройка записана, но значение при чтении отличается от ожидаемого. Повторите попытку.", "เขียนการตั้งค่าแล้วแต่ค่าที่อ่านกลับไม่ตรงกับที่คาดไว้ โปรดลองอีกครั้ง");
    row("repo_screen_on", "화면 읽기(화면 텍스트·스크린샷 사용)를 켰어요.", "Turned on screen reading (screen text and screenshots).", "已开启屏幕读取（屏幕文字与截图）。", "画面読み取り（画面テキスト・スクリーンショット）をオンにしました。", "Включено чтение экрана (текст экрана и снимки).", "เปิดการอ่านหน้าจอแล้ว (ข้อความหน้าจอและภาพหน้าจอ)");
    row("repo_screen_off", "화면 읽기를 껐어요.", "Turned off screen reading.", "已关闭屏幕读取。", "画面読み取りをオフにしました。", "Чтение экрана отключено.", "ปิดการอ่านหน้าจอแล้ว");
    row("repo_breeno_missing", "Breeno 앱(com.heytap.speechassist)이 없어요.", "The Breeno app (com.heytap.speechassist) is missing.", "没有 Breeno 应用（com.heytap.speechassist）。", "Breeno アプリ (com.heytap.speechassist) がありません。", "Приложение Breeno (com.heytap.speechassist) отсутствует.", "ไม่มีแอป Breeno (com.heytap.speechassist)");
    row("repo_breeno_already_disabled", "Breeno는 이미 비활성 상태예요.", "Breeno is already disabled.", "Breeno 已处于停用状态。", "Breeno はすでに無効です。", "Breeno уже отключён.", "Breeno ถูกปิดใช้งานอยู่แล้ว");
    row("repo_breeno_disable_failed", "Breeno 비활성화 실패: {1}", "Failed to disable Breeno: {1}", "停用 Breeno 失败：{1}", "Breeno の無効化に失敗: {1}", "Не удалось отключить Breeno: {1}", "ปิดใช้งาน Breeno ไม่สำเร็จ: {1}");
    row("repo_breeno_still_active", "명령은 실행됐지만 Breeno가 아직 활성 상태로 보여요.", "The command ran, but Breeno still appears enabled.", "命令已执行，但 Breeno 仍显示为启用。", "コマンドは実行されましたが、Breeno はまだ有効に見えます。", "Команда выполнена, но Breeno всё ещё выглядит включённым.", "รันคำสั่งแล้วแต่ Breeno ยังดูเหมือนเปิดใช้งานอยู่");
    row("repo_breeno_disabled", "Breeno를 비활성화했어요. (삭제하지 않아야 하단 바 감지 로그가 남아요.)", "Disabled Breeno. (Do not uninstall it, or the bottom-bar log disappears.)", "已停用 Breeno。（不要卸载，否则底部导航栏检测日志会消失。）", "Breeno を無効にしました。（削除しないでください。削除すると下部バー検知ログが残りません。）", "Breeno отключён. (Не удаляйте его, иначе журнал нижней панели пропадёт.)", "ปิดใช้งาน Breeno แล้ว (อย่าถอนการติดตั้ง มิฉะนั้นบันทึกการตรวจจับแถบด้านล่างจะหายไป)");
    row("repo_breeno_cannot_restore", "Breeno 앱이 없어 복원할 수 없어요.", "The Breeno app is missing, so it cannot be restored.", "没有 Breeno 应用，无法恢复。", "Breeno アプリがないため復元できません。", "Приложение Breeno отсутствует, восстановить нельзя.", "ไม่มีแอป Breeno จึงคืนค่าไม่ได้");
    row("repo_breeno_already_enabled", "Breeno는 이미 활성 상태예요.", "Breeno is already enabled.", "Breeno 已处于启用状态。", "Breeno はすでに有効です。", "Breeno уже включён.", "Breeno เปิดใช้งานอยู่แล้ว");
    row("repo_breeno_restore_failed", "Breeno 복원 실패: {1}", "Failed to restore Breeno: {1}", "恢复 Breeno 失败：{1}", "Breeno の復元に失敗: {1}", "Не удалось восстановить Breeno: {1}", "คืนค่า Breeno ไม่สำเร็จ: {1}");
    row("repo_breeno_restore_verify_failed", "명령은 실행됐지만 Breeno 상태 확인에 실패했어요.", "The command ran, but checking Breeno's state failed.", "命令已执行，但检查 Breeno 状态失败。", "コマンドは実行されましたが、Breeno の状態確認に失敗しました。", "Команда выполнена, но проверить состояние Breeno не удалось.", "รันคำสั่งแล้วแต่ตรวจสอบสถานะ Breeno ไม่สำเร็จ");
    row("repo_breeno_restored", "Breeno를 다시 활성화했어요.", "Re-enabled Breeno.", "已重新启用 Breeno。", "Breeno を再度有効にしました。", "Breeno снова включён.", "เปิดใช้งาน Breeno อีกครั้งแล้ว");
    row("repo_restore_no_backup", "저장된 초기값(backup.env)이 없어 순정 복구를 할 수 없어요.", "No saved original values (backup.env), so stock restore is unavailable.", "没有保存的初始值（backup.env），无法恢复原厂。", "保存された初期値 (backup.env) がないため、純正に復元できません。", "Нет сохранённых исходных значений (backup.env) — восстановление недоступно.", "ไม่มีค่าเดิมที่บันทึกไว้ (backup.env) จึงคืนค่าต้นฉบับไม่ได้");
    row("repo_restore_parse_failed", "backup.env를 해석하지 못했어요.", "Could not parse backup.env.", "无法解析 backup.env。", "backup.env を解析できませんでした。", "Не удалось разобрать backup.env.", "อ่าน backup.env ไม่ได้");
    row("repo_restore_failed", "순정 복구 실패: {1}", "Stock restore failed: {1}", "恢复原厂失败：{1}", "純正復元に失敗: {1}", "Не удалось восстановить заводские значения: {1}", "คืนค่าต้นฉบับไม่สำเร็จ: {1}");
    row("repo_restore_cleanup_failed", "저장해 둔 순정 값으로 되돌렸어요. (backup.env 정리는 실패했지만 값은 복구됐어요)", "Restored the saved original values. (Cleaning up backup.env failed, but the values were restored.)", "已还原为保存的初始值。（清理 backup.env 失败，但值已恢复）", "保存した純正値に戻しました。（backup.env の整理には失敗しましたが、値は復元されました）", "Сохранённые исходные значения восстановлены. (Удалить backup.env не удалось, но значения восстановлены.)", "คืนค่าเดิมที่บันทึกไว้แล้ว (ล้าง backup.env ไม่สำเร็จแต่คืนค่าแล้ว)");
    row("repo_restored", "저장해 둔 순정 값으로 되돌렸어요.", "Restored the saved original values.", "已还原为保存的初始值。", "保存した純正値に戻しました。", "Сохранённые исходные значения восстановлены.", "คืนค่าเดิมที่บันทึกไว้แล้ว");
    row("repo_restore_mismatch", "복구 명령은 실행됐지만 일부 값이 저장된 초기값과 달라요. backup.env는 그대로 남겨 뒀으니 [순정 복구]를 다시 시도하거나 상태 카드를 확인해 주세요.", "The restore ran, but some values differ from the saved originals. backup.env was kept, so try [Restore stock] again or check the status card.", "恢复命令已执行，但部分值与保存的初始值不同。backup.env 已保留，请重试[恢复原厂]或查看状态卡。", "復元コマンドは実行されましたが、一部の値が保存した初期値と異なります。backup.env は残してあるので、[純正に復元] を再試行するか状態カードを確認してください。", "Команда восстановления выполнена, но некоторые значения отличаются от сохранённых. backup.env сохранён — повторите [Восстановить заводские] или проверьте карточку состояния.", "รันคำสั่งคืนค่าแล้วแต่ค่าบางส่วนต่างจากค่าเดิมที่บันทึกไว้ ยังเก็บ backup.env ไว้ ลอง [คืนค่าต้นฉบับ] อีกครั้งหรือตรวจสอบการ์ดสถานะ");
    row("tr_log_prepare_failed", "준비 실패 · {1}", "Preparation failed · {1}", "准备失败 · {1}", "準備失敗 · {1}", "Ошибка подготовки · {1}", "เตรียมการไม่สำเร็จ · {1}");
    row("tr_log_no_response_retry", "✗ {1} · 무응답 → 1회 재시작 후 재시도", "✗ {1} · no response → restart once and retry", "✗ {1} · 无响应 → 重启一次后重试", "✗ {1} · 無応答 → 1回再起動して再試行", "✗ {1} · нет ответа → перезапуск и повтор", "✗ {1} · ไม่ตอบสนอง → รีสตาร์ทหนึ่งครั้งแล้วลองใหม่");
    row("tr_log_no_response_fallback", "✗ {1} · 응답 없음 → 기존 경로", "✗ {1} · no response → existing route", "✗ {1} · 无响应 → 原路径", "✗ {1} · 応答なし → 既存経路", "✗ {1} · нет ответа → прежний маршрут", "✗ {1} · ไม่มีการตอบสนอง → เส้นทางเดิม");
    row("tr_log_response_fallback", "✗ {1} · {2} → 기존 경로", "✗ {1} · {2} → existing route", "✗ {1} · {2} → 原路径", "✗ {1} · {2} → 既存経路", "✗ {1} · {2} → прежний маршрут", "✗ {1} · {2} → เส้นทางเดิม");
    row("tr_log_su_needed", "su 권한이 필요해요 · {1}", "su permission is required · {1}", "需要 su 权限 · {1}", "su の権限が必要です · {1}", "Нужно разрешение su · {1}", "ต้องมีสิทธิ์ su · {1}");
    row("tr_log_google_unusable", "Google 앱이 설치되어 있지 않거나 사용 중지 상태예요.", "The Google app is not installed or is disabled.", "Google 应用未安装或已停用。", "Google アプリがインストールされていないか無効です。", "Приложение Google не установлено или отключено.", "แอป Google ยังไม่ได้ติดตั้งหรือถูกปิดใช้งาน");
    row("root_err_no_launch", "명령을 실행할 수 없어요.", "Could not launch the command.", "无法执行命令。", "コマンドを実行できません。", "Не удалось запустить команду.", "เรียกใช้คำสั่งไม่ได้");
    row("root_err_timeout", "명령이 응답하지 않아 시간 초과로 중단했어요.", "The command did not respond and timed out.", "命令无响应，已超时中止。", "コマンドが応答しないためタイムアウトで中断しました。", "Команда не отвечает — прервано по таймауту.", "คำสั่งไม่ตอบสนอง จึงหยุดเพราะหมดเวลา");

    // ---- v1.0.0: Liquid Glass tabs, settings, in-app update, real-device tips ----
    row("tab_home", "홈", "Home", "首页", "ホーム", "Главная", "หน้าแรก");
    row("tab_guide", "가이드", "Guide", "指南", "ガイド", "Руководство", "คู่มือ");
    row("a11y_tab_selected", "{1} 탭, 선택됨", "{1} tab, selected", "{1} 标签页，已选择", "{1} タブ、選択中", "Вкладка «{1}» выбрана", "แท็บ {1} ถูกเลือก");
    row("a11y_tab_unselected", "{1} 탭, 눌러서 전환", "{1} tab, tap to switch", "{1} 标签页，点按切换", "{1} タブ、タップして切り替え", "Вкладка «{1}», нажмите, чтобы открыть", "แท็บ {1} แตะเพื่อสลับ");
    row("theme_title", "테마", "Theme", "主题", "テーマ", "Тема", "ธีม");
    row("theme_summary", "다크·라이트·자동(시스템) 테마를 고르면 바로 적용돼요.", "Pick dark, light or auto (system); it applies right away.", "选择深色、浅色或自动（系统）主题，立即生效。", "ダーク・ライト・自動（システム）テーマを選ぶとすぐに反映されます。", "Выберите тёмную, светлую или авто (система) тему — применится сразу.", "เลือกธีมมืด สว่าง หรืออัตโนมัติ (ระบบ) แล้วมีผลทันที");
    row("theme_dark", "다크", "Dark", "深色", "ダーク", "Тёмная", "มืด");
    row("theme_light", "라이트", "Light", "浅色", "ライト", "Светлая", "สว่าง");
    row("theme_auto", "자동(시스템)", "Auto (system)", "自动（系统）", "自動（システム）", "Авто (система)", "อัตโนมัติ (ระบบ)");
    row("theme_auto_hint", "자동은 태블릿의 다크 모드를 따라가고, 시스템이 바뀌면 화면과 도크 색상도 바로 따라 바뀌어요.", "Auto follows the tablet's dark mode; when the system switches, the screen and dock colors follow right away.", "自动会跟随平板的深色模式，系统切换时屏幕和程序坞颜色也会立即随之变化。", "自動はタブレットのダークモードに合わせ、システムが切り替わると画面とドックの色もすぐに変わります。", "Авто следует тёмной теме планшета: при смене системной темы экран и цвета дока сразу меняются.", "อัตโนมัติจะตามโหมดมืดของแท็บเล็ต เมื่อระบบเปลี่ยน สีหน้าจอและแท่นด้านล่างจะเปลี่ยนตามทันที");
    // ---- v0.0.3: saved PC profiles, Wake-on-LAN, playback presets ----
    row("profile_sec", "저장된 PC", "Saved PCs", "已保存的 PC", "保存済み PC", "Сохранённые ПК", "PC ที่บันทึกไว้");
    row("profile_empty", "아직 저장된 PC가 없어요. 아래에서 연결 정보를 입력하고 '현재 PC 저장'을 누르세요.", "No saved PCs yet. Enter the connection below and tap 'Save current PC'.", "还没有保存的 PC。在下方输入连接信息后点按“保存当前 PC”。", "保存済みの PC はまだありません。下で接続情報を入力し「現在の PC を保存」を押してください。", "Сохранённых ПК пока нет. Введите данные подключения ниже и нажмите «Сохранить этот ПК».", "ยังไม่มี PC ที่บันทึกไว้ ป้อนข้อมูลเชื่อมต่อด้านล่างแล้วแตะ 'บันทึก PC ปัจจุบัน'");
    row("profile_caption", "탭하면 1번에 전환해요. 집 PC·매장 PC를 오가며 써 보세요.", "Tap once to switch. Jump between your home and shop PCs.", "点按即可一键切换，在家用 PC 和店里 PC 之间快速切换。", "タップ 1 回で切り替え。自宅 PC と店舗 PC を行き来できます。", "Нажмите, чтобы переключиться одним касанием — между домашним и рабочим ПК.", "แตะครั้งเดียวเพื่อสลับ ไปมาระหว่าง PC ที่บ้านและที่ร้านได้");
    row("profile_save_btn", "현재 PC 저장", "Save current PC", "保存当前 PC", "現在の PC を保存", "Сохранить этот ПК", "บันทึก PC ปัจจุบัน");
    row("profile_save_title", "프로필 이름", "Profile name", "配置文件名称", "プロフィール名", "Название профиля", "ชื่อโปรไฟล์");
    row("profile_save_hint", "예: 집 PC, 매장 PC", "e.g. Home PC, Shop PC", "例如：家里 PC、店里 PC", "例: 自宅 PC、店舗 PC", "напр. Домашний ПК, Рабочий ПК", "เช่น PC บ้าน, PC ร้าน");
    row("profile_save_ok", "저장", "Save", "保存", "保存", "Сохранить", "บันทึก");
    row("profile_saved_toast", "프로필 '{1}'에 저장했어요", "Saved to profile '{1}'", "已保存到配置文件“{1}”", "プロフィール「{1}」に保存しました", "Сохранено в профиль «{1}»", "บันทึกในโปรไฟล์ '{1}' แล้ว");
    row("profile_updated_toast", "프로필 '{1}'을(를) 업데이트했어요", "Updated profile '{1}'", "已更新配置文件“{1}”", "プロフィール「{1}」を更新しました", "Профиль «{1}» обновлён", "อัปเดตโปรไฟล์ '{1}' แล้ว");
    row("profile_switch_toast", "'{1}'(으)로 전환 중…", "Switching to '{1}'…", "正在切换到“{1}”…", "「{1}」に切り替え中…", "Переключение на «{1}»…", "กำลังสลับไปยัง '{1}'…");
    row("profile_delete_btn", "{1} 삭제", "Delete {1}", "删除 {1}", "{1} を削除", "Удалить {1}", "ลบ {1}");
    row("profile_delete_title", "프로필을 삭제할까요?", "Delete this profile?", "删除该配置文件？", "プロフィールを削除しますか？", "Удалить профиль?", "ลบโปรไฟล์นี้หรือไม่?");
    row("profile_delete_body", "'{1}' 프로필이 저장된 목록에서 삭제돼요.", "The '{1}' profile will be removed from the saved list.", "将从已保存列表中移除配置文件“{1}”。", "プロフィール「{1}」を保存リストから削除します。", "Профиль «{1}» будет удалён из списка.", "โปรไฟล์ '{1}' จะถูกลบออกจากรายการที่บันทึกไว้");
    row("profile_delete_ok", "삭제", "Delete", "删除", "削除", "Удалить", "ลบ");
    row("profile_deleted_toast", "프로필을 삭제했어요", "Profile deleted", "已删除配置文件", "プロフィールを削除しました", "Профиль удалён", "ลบโปรไฟล์แล้ว");
    row("profile_full_toast", "프로필은 최대 12개까지 저장할 수 있어요", "You can save up to 12 profiles", "最多可保存 12 个配置文件", "プロフィールは最大 12 個まで保存できます", "Можно сохранить до 12 профилей", "บันทึกโปรไฟล์ได้สูงสุด 12 โปรไฟล์");
    // ---- v0.0.7: profile edit / duplicate dialog + server version·ping RTT in the status caption ----
    row("profile_edit_btn", "편집", "Edit", "编辑", "編集", "Изменить", "แก้ไข");
    row("profile_duplicate_btn", "복제", "Duplicate", "复制", "複製", "Дублировать", "ทำสำเนา");
    row("profile_edit_title", "PC 프로필 편집", "Edit PC profile", "编辑 PC 配置文件", "PC プロフィールを編集", "Изменить профиль ПК", "แก้ไขโปรไฟล์ PC");
    row("profile_copy_suffix", " 복사", " copy", " 副本", " のコピー", " (копия)", " สำเนา");
    row("profile_edit_port_bad", "포트는 1~65535 사이 숫자로 입력하세요", "Enter a port number between 1 and 65535", "请输入 1~65535 之间的端口号", "ポートは 1〜65535 の数字で入力してください", "Введите порт от 1 до 65535", "กรอกพอร์ตเป็นตัวเลข 1–65535");
    row("profile_edit_conflict", "이미 같은 주소·포트를 쓰는 프로필이 있어요: {1}", "Another profile already uses this address and port: {1}", "已有配置文件使用相同的地址和端口：{1}", "同じアドレス・ポートのプロフィールが既にあります: {1}", "Профиль с таким адресом и портом уже есть: {1}", "มีโปรไฟล์ที่ใช้ที่อยู่และพอร์ตนี้อยู่แล้ว: {1}");
    row("a11y_profile_selected", "{1} 프로필, 선택됨", "{1} profile, selected", "{1} 配置文件，已选择", "{1} プロフィール、選択中", "Профиль «{1}», выбран", "โปรไฟล์ {1} ถูกเลือก");
    row("a11y_profile_unselected", "{1} 프로필, 눌러서 전환", "{1} profile, tap to switch", "{1} 配置文件，点按切换", "{1} プロフィール、タップして切り替え", "Профиль «{1}», нажмите для переключения", "โปรไฟล์ {1} แตะเพื่อสลับ");
    row("mac_label", "MAC 주소 (Wake-on-LAN, 선택)", "MAC address (Wake-on-LAN, optional)", "MAC 地址（Wake-on-LAN，可选）", "MAC アドレス（Wake-on-LAN、任意）", "MAC-адрес (Wake-on-LAN, необязательно)", "ที่อยู่ MAC (Wake-on-LAN ไม่บังคับ)");
    row("mac_hint", "AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF");
    row("wol_btn", "PC 깨우기 (WOL)", "Wake PC (WOL)", "唤醒 PC（WOL）", "PC を起動 (WOL)", "Разбудить ПК (WOL)", "ปลุก PC (WOL)");
    row("wol_caption", "MAC을 입력한 PC가 절전 중일 때 같은 Wi-Fi에서 깨워요. (UDP 9 브로드캐스트)", "Wakes a sleeping PC on the same Wi-Fi when its MAC is entered (UDP 9 broadcast).", "输入 MAC 后，可在同一 Wi-Fi 中唤醒处于睡眠的 PC（UDP 9 广播）。", "MAC を入力した PC がスリープ中でも同じ Wi-Fi から起こせます（UDP 9 ブロードキャスト）。", "Разбудит спящий ПК в той же Wi-Fi по MAC-адресу (широковещательный UDP 9).", "ปลุก PC ที่หลับอยู่ผ่าน Wi-Fi เดียวกันเมื่อป้อน MAC (ออกอากาศ UDP 9)");
    row("wol_sent_toast", "PC 깨우기 신호를 보냈어요", "Wake-on-LAN signal sent", "已发送唤醒信号", "起動信号を送りました", "Сигнал пробуждения отправлен", "ส่งสัญญาณปลุก PC แล้ว");
    row("wol_failed_toast", "깨우기 신호를 보내지 못했어요", "Could not send the wake signal", "未能发送唤醒信号", "起動信号を送信できませんでした", "Не удалось отправить сигнал пробуждения", "ส่งสัญญาณปลุกไม่สำเร็จ");
    row("mac_invalid_toast", "MAC 주소 형식이 올바르지 않아요 (AA:BB:CC:DD:EE:FF)", "Invalid MAC address (AA:BB:CC:DD:EE:FF)", "MAC 地址格式不正确（AA:BB:CC:DD:EE:FF）", "MAC アドレスの形式が正しくありません（AA:BB:CC:DD:EE:FF）", "Неверный формат MAC-адреса (AA:BB:CC:DD:EE:FF)", "รูปแบบที่อยู่ MAC ไม่ถูกต้อง (AA:BB:CC:DD:EE:FF)");
    row("pb_sec_label", "재생 조작 (영상·음악)", "Playback (video · music)", "播放控制（视频·音乐）", "再生操作（動画・音楽）", "Управление воспроизведением", "ควบคุมการเล่น (วิดีโอ·เพลง)");
    row("pb_back", "5초 뒤로", "−5s", "后退 5 秒", "5 秒戻る", "−5 с", "ถอย 5 วิ");
    row("pb_play", "재생·정지", "Play/Pause", "播放·暂停", "再生·一時停止", "Пуск/пауза", "เล่น·หยุด");
    row("pb_fwd", "5초 앞으로", "+5s", "前进 5 秒", "5 秒進む", "+5 с", "เดิน 5 วิ");
    row("pb_mute", "M 음소거", "M mute", "M 静音", "M ミュート", "M без звука", "M ปิดเสียง");
    row("pb_caption", "YouTube·넷플릭스에서 ←/→ 5초 이동, Space 재생·일시정지, M 음소거예요.", "In YouTube/Netflix: ←/→ seek 5 s, Space play/pause, M mute.", "在 YouTube·Netflix 中：←/→ 前进后退 5 秒，Space 播放·暂停，M 静音。", "YouTube・Netflix で ←/→ は 5 秒移動、Space は再生・一時停止、M はミュートです。", "В YouTube/Netflix: ←/→ — ±5 с, Space — пуск/пауза, M — без звука.", "ใน YouTube·Netflix: ←/→ เลื่อน 5 วินาที, Space เล่น·หยุด, M ปิดเสียง");
    row("update_popup_title", "실행 시 업데이트 알림 팝업", "Update popup on app launch", "启动时更新弹窗提示", "起動時のアップデート通知ポップアップ", "Окно обновления при запуске", "ป๊อปอัปแจ้งอัปเดตเมื่อเปิดแอป");
    row("update_popup_caption", "켜면 앱을 열 때 새 버전이 있으면 바로 팝업으로 알려요. 끄면 자동으로 확인하거나 팝업을 띄우지 않고 [업데이트 확인] 버튼으로만 확인해요.", "On: checks when the app opens and shows a popup right away if a newer version exists. Off: no automatic check or popup — only the [Check for updates] button checks.", "开启：打开应用时若发现新版本立即弹窗。关闭：不会自动检查或弹窗，只用 [检查更新] 按钮手动检查。", "オン：アプリを開いたときに新しい版があればすぐポップアップで知らせます。オフ：自動確認・ポップアップを行わず、[アップデートを確認] ボタンでのみ確認します。", "Вкл.: при открытии приложения проверяет наличие новой версии и сразу показывает окно. Выкл.: автоматическая проверка и окно не показываются — только кнопка [Проверить обновления].", "เปิด: เมื่อเปิดแอปจะตรวจสอบและเด้งป๊อปอัปทันทีหากมีเวอร์ชันใหม่ ปิด: จะไม่ตรวจหรือเด้งป๊อปอัปอัตโนมัติ ใช้ปุ่ม [ตรวจสอบอัปเดต] เท่านั้น");
    row("update_check_btn", "업데이트 확인", "Check for updates", "检查更新", "アップデートを確認", "Проверить обновления", "ตรวจสอบอัปเดต");
    row("update_checking", "업데이트 확인 중…", "Checking for updates…", "正在检查更新…", "アップデートを確認中…", "Проверка обновлений…", "กำลังตรวจสอบอัปเดต…");
    row("update_up_to_date", "최신 버전({1})을 쓰고 있어요.", "You're on the latest version ({1}).", "已是最新版本（{1}）。", "最新バージョン（{1}）です。", "Установлена последняя версия ({1}).", "ใช้เวอร์ชันล่าสุด ({1}) อยู่");
    row("update_available", "새 버전 {1}이(가) 있어요 (현재 {2}).", "New version {1} is available (current {2}).", "有新版本 {1}（当前 {2}）。", "新しいバージョン {1} があります（現在 {2}）。", "Доступна новая версия {1} (сейчас {2}).", "มีเวอร์ชันใหม่ {1} (ปัจจุบัน {2})");
    row("update_failed", "업데이트를 확인하지 못했어요. ({1})", "Could not check for updates. ({1})", "无法检查更新。（{1}）", "アップデートを確認できませんでした。（{1}）", "Не удалось проверить обновления. ({1})", "ตรวจสอบอัปเดตไม่สำเร็จ ({1})");
    row("update_last_checked", "마지막 확인: {1}", "Last checked: {1}", "上次检查：{1}", "最後の確認: {1}", "Последняя проверка: {1}", "ตรวจสอบล่าสุด: {1}");
    // ---- v0.1.30: update check history (last three results on the update card) ----
    row("update_history_title", "확인 기록 (최근 {1}건)", "Check history (last {1})", "检查记录（最近 {1} 条）", "確認履歴（最近 {1} 件）", "История проверок (последние {1})", "ประวัติการตรวจสอบ (ล่าสุด {1} รายการ)");
    row("update_hist_ok", "성공", "OK", "成功", "成功", "Успешно", "สำเร็จ");
    row("update_hist_fail", "실패", "Failed", "失败", "失敗", "Ошибка", "ล้มเหลว");
    // ---- v0.1.30: elapsed ms per check record + recent success-rate line (PadCTS v1.3.10 · NextStop v0.1.30) ----
    row("update_hist_elapsed", "{1} ms", "{1} ms", "{1} ms", "{1} ms", "{1} ms", "{1} ms");
    row("update_hist_success_rate", "최근 {1}건 중 성공 {2}건 ({3}%)", "Recent {1}: {2} OK ({3}%)", "最近 {1} 次中成功 {2} 次（{3}%）", "直近 {1} 件中 成功 {2} 件（{3}%）", "Из последних {1}: успешно {2} ({3}%)", "ล่าสุด {1} รายการ สำเร็จ {2} รายการ ({3}%)");
    // ---- v0.1.30: check-history [기록 비우기] + classified failure reasons (NextStop v0.1.30 cross-patch) ----
    row("update_history_clear_btn", "기록 비우기", "Clear history", "清除记录", "履歴を消去", "Очистить историю", "ล้างประวัติ");
    row("update_history_clear_a11y", "업데이트 확인 기록 {1}건 비우기", "Clear {1} update check history entries", "清除 {1} 条更新检查记录", "アップデート確認履歴 {1} 件を消去", "Очистить историю проверок ({1})", "ล้างประวัติการตรวจสอบอัปเดต {1} รายการ");
    row("update_history_clear_title", "확인 기록을 비울까요?", "Clear the check history?", "要清除检查记录吗？", "確認履歴を消去しますか？", "Очистить историю проверок?", "ล้างประวัติการตรวจสอบหรือไม่?");
    row("update_history_clear_body", "최근 업데이트 확인 기록 {1}건을 지웁니다. 마지막 확인 결과와 받아 둔 업데이트는 그대로 남습니다.", "Clears the last {1} update check results. The latest result and any downloaded update stay.", "将清除最近 {1} 条更新检查记录。上次检查结果和已下载的更新会保留。", "最近のアップデート確認履歴 {1} 件を消去します。最後の確認結果とダウンロード済みの更新はそのまま残ります。", "Удаляет последние результаты проверки обновлений ({1}). Последний результат и загруженное обновление остаются.", "จะล้างประวัติการตรวจสอบอัปเดตล่าสุด {1} รายการ ผลล่าสุดและการอัปเดตที่ดาวน์โหลดไว้จะยังคงอยู่");
    row("update_history_clear_ok", "비우기", "Clear", "清除", "消去", "Очистить", "ล้าง");
    row("update_history_cleared_toast", "업데이트 확인 기록을 비웠어요", "Update check history cleared", "已清除更新检查记录", "アップデート確認履歴を消去しました", "История проверок обновлений очищена", "ล้างประวัติการตรวจสอบอัปเดตแล้ว");
    row("update_fail_offline", "오프라인", "Offline", "离线", "オフライン", "Офлайн", "ออฟไลน์");
    row("update_fail_timeout", "시간 초과", "Timed out", "超时", "タイムアウト", "Тайм-аут", "หมดเวลา");
    row("update_fail_http403", "HTTP 403 (한도 초과·접근 거부)", "HTTP 403 (rate limit · denied)", "HTTP 403（限流·拒绝访问）", "HTTP 403（レート制限・拒否）", "HTTP 403 (лимит · запрет)", "HTTP 403 (จำกัดอัตรา·ปฏิเสธ)");
    row("update_fail_http", "HTTP {1}", "HTTP {1}", "HTTP {1}", "HTTP {1}", "HTTP {1}", "HTTP {1}");
    row("update_fail_tls", "보안 연결 실패", "Secure connection failed", "安全连接失败", "セキュア接続に失敗", "Ошибка защищённого соединения", "การเชื่อมต่อแบบปลอดภัยล้มเหลว");
    row("update_fail_format", "응답 형식 오류", "Unexpected response format", "响应格式错误", "応答形式のエラー", "Неверный формат ответа", "รูปแบบการตอบกลับผิดพลาด");
    row("update_fail_redirect", "리다이렉트 차단", "Redirect blocked", "重定向被阻止", "リダイレクトを遮断", "Редирект заблокирован", "บล็อกการเปลี่ยนเส้นทาง");
    // v0.1.30: check-history detail expansion, last success, next steps, summary and diagnostics
    row("update_hist_summary", "성공 {1} · 실패 {2}", "OK {1} · Failed {2}", "成功 {1} · 失败 {2}", "成功 {1} · 失敗 {2}", "успех {1} · ошибка {2}", "สำเร็จ {1} · ล้มเหลว {2}");
    row("update_next_title", "다음 행동", "Next step", "下一步", "次の行動", "Что сделать", "สิ่งที่ควรทำต่อ");
    row("update_next_offline", "인터넷 연결을 확인한 뒤 [업데이트 확인]을 다시 눌러 주세요.", "Check your internet connection, then tap [Check for updates] again.", "请检查网络连接后再次点按 [检查更新]。", "インターネット接続を確認してから [アップデートを確認] をもう一度押してください。", "Проверьте подключение к интернету и снова нажмите [Проверить обновления].", "ตรวจสอบการเชื่อมต่ออินเทอร์เน็ตแล้วแตะ [ตรวจสอบอัปเดต] อีกครั้ง");
    row("update_next_http_403", "GitHub 요청 한도일 수 있어요. 15분 뒤 다시 확인하거나 [릴리스 페이지 열기]로 직접 받아 주세요.", "GitHub may be limiting requests. Try again in 15 minutes, or tap [Open release page] to download it directly.", "可能是 GitHub 请求次数受限。请 15 分钟后再试，或点按 [打开发布页面] 直接下载。", "GitHub のリクエスト上限の可能性があります。15 分後に再確認するか、[リリースページを開く] から直接ダウンロードしてください。", "Возможно, исчерпан лимит запросов GitHub. Повторите попытку через 15 минут или нажмите [Открыть страницу релиза], чтобы скачать вручную.", "อาจถึงขีดจำกัดคำขอของ GitHub ลองใหม่อีกครั้งใน 15 นาที หรือแตะ [เปิดหน้ารีลีส] เพื่อดาวน์โหลดเอง");
    row("update_next_timeout", "네트워크가 느려요. 연결을 확인한 뒤 [업데이트 확인]을 다시 눌러 주세요.", "The network is slow. Check the connection, then tap [Check for updates] again.", "网络较慢。请检查连接后再次点按 [检查更新]。", "ネットワークが遅いようです。接続を確認してから [アップデートを確認] をもう一度押してください。", "Сеть работает медленно. Проверьте подключение и снова нажмите [Проверить обновления].", "เครือข่ายช้า ลองตรวจสอบการเชื่อมต่อแล้วแตะ [ตรวจสอบอัปเดต] อีกครั้ง");
    row("update_fail_http_label", "HTTP", "HTTP", "HTTP", "HTTP", "HTTP", "HTTP");
    row("update_fail_other", "기타 오류", "Other error", "其他错误", "その他", "Другая ошибка", "ข้อผิดพลาดอื่น");
    row("update_last_success", "마지막 성공 확인: {1}", "Last successful check: {1}", "上次成功检查：{1}", "最後に成功した確認: {1}", "Последняя успешная проверка: {1}", "ตรวจสอบสำเร็จล่าสุด: {1}");
    row("update_last_success_label", "마지막 성공 확인", "Last successful check", "上次成功检查", "最後に成功した確認", "Последняя успешная проверка", "ตรวจสอบสำเร็จล่าสุด");
    row("update_last_success_none", "마지막 성공 확인: 없음", "Last successful check: never", "上次成功检查：无", "最後に成功した確認: なし", "Последняя успешная проверка: нет", "ตรวจสอบสำเร็จล่าสุด: ไม่มี");
    row("update_history_detail_show", "상세 보기", "Details", "详情", "詳細", "Подробнее", "รายละเอียด");
    row("update_history_detail_hide", "접기", "Hide", "收起", "閉じる", "Свернуть", "ย่อ");
    row("update_history_detail_a11y_show", "확인 기록 상세 보기, 실패 사유 원문과 다음 행동 안내", "Show check history details: raw failure reasons and next steps", "查看检查记录详情：失败原因原文和下一步", "確認履歴の詳細（失敗理由の原文と次の行動）を表示", "Показать подробности истории: текст ошибок и что делать", "แสดงรายละเอียดประวัติการตรวจสอบ ข้อความสาเหตุและขั้นตอนถัดไป");
    row("update_history_detail_a11y_hide", "확인 기록 상세 접기", "Hide check history details", "收起检查记录详情", "確認履歴の詳細を閉じる", "Скрыть подробности истории проверок", "ย่อรายละเอียดประวัติการตรวจสอบ");
    row("update_hist_detail_next", "다음 행동: {1}", "Next step: {1}", "下一步：{1}", "次の行動: {1}", "Что делать: {1}", "ขั้นตอนถัดไป: {1}");
    row("update_hist_detail_raw", "원문: {1}", "Raw: {1}", "原文：{1}", "原文: {1}", "Текст ошибки: {1}", "ข้อความต้นทาง: {1}");
    row("update_diag_title", "[PadRemote 업데이트 진단]", "[PadRemote update diagnostics]", "[PadRemote 更新诊断]", "[PadRemote アップデート診断]", "[Диагностика обновлений PadRemote]", "[ข้อมูลวินิจฉัยการอัปเดต PadRemote]");
    row("update_diag_app", "앱", "App", "应用", "アプリ", "Приложение", "แอป");
    row("update_diag_last", "마지막 확인", "Last check", "上次检查", "最後の確認", "Последняя проверка", "การตรวจล่าสุด");
    row("update_diag_none", "없음", "none", "无", "なし", "нет", "ไม่มี");
    row("update_diag_history", "확인 기록 (최근 {1}건)", "Check history (last {1})", "检查记录（最近 {1} 条）", "確認履歴（最近 {1} 件）", "История проверок (последние {1})", "ประวัติการตรวจ (ล่าสุด {1} รายการ)");
    row("update_diag_note", "※ 업데이트 확인 기록만 담았고 토큰·PC 주소는 넣지 않았어요.", "Note: this only carries update-check records — no tokens or PC addresses.", "注：仅包含更新检查记录，不含令牌或 PC 地址。", "※ アップデート確認の履歴のみで、トークンや PC アドレスは含みません。", "※ Только история проверок обновлений — без токенов и адресов ПК.", "※ มีเฉพาะประวัติการตรวจสอบอัปเดต ไม่มีโทเคนหรือที่อยู่ PC");
    row("update_diag_copy_btn", "진단 복사", "Copy log", "复制诊断", "診断コピー", "Копировать", "คัดลอก");
    row("update_diag_share_btn", "진단 공유", "Share log", "分享诊断", "診断共有", "Поделиться", "แชร์");
    row("update_diag_copy_a11y", "업데이트 확인 기록 진단을 클립보드에 복사", "Copy the update check diagnostics to the clipboard", "将更新检查诊断复制到剪贴板", "アップデート確認の診断をクリップボードにコピー", "Копировать диагностику проверки обновлений в буфер обмена", "คัดลอกการวินิจฉัยการตรวจสอบอัปเดตไปยังคลิปบอร์ด");
    row("update_diag_share_a11y", "업데이트 확인 기록 진단을 다른 앱으로 공유", "Share the update check diagnostics with another app", "将更新检查诊断分享到其他应用", "アップデート確認の診断を他のアプリへ共有", "Поделиться диагностикой проверки обновлений с другим приложением", "แชร์การวินิจฉัยการตรวจสอบอัปเดตไปยังแอปอื่น");
    row("update_diag_copied_toast", "업데이트 확인 진단을 복사했어요", "Update check diagnostics copied", "已复制更新检查诊断", "アップデート確認の診断をコピーしました", "Диагностика проверки обновлений скопирована", "คัดลอกการวินิจฉัยการตรวจสอบอัปเดตแล้ว");
    row("update_diag_share_chooser", "업데이트 확인 진단 공유", "Share update check diagnostics", "分享更新检查诊断", "アップデート確認の診断を共有", "Поделиться диагностикой проверки обновлений", "แชร์การวินิจฉัยการตรวจสอบอัปเดต");
    row("update_diag_share_fallback_copied", "공유 화면을 열 수 없어 진단을 복사했어요", "Could not open the share sheet, so the diagnostics were copied", "无法打开分享面板，已复制诊断信息", "共有画面を開けないため、診断をコピーしました", "Не удалось открыть меню «Поделиться» — диагностика скопирована", "เปิดหน้าจอแชร์ไม่ได้ จึงคัดลอกการวินิจฉัยไว้แทน");
    row("update_diag_share_fallback_failed", "공유 화면을 열 수 없고 진단도 복사하지 못했어요", "Could not open the share sheet or copy the diagnostics", "无法打开分享面板，也无法复制诊断信息", "共有画面を開けず、診断もコピーできませんでした", "Не удалось открыть меню «Поделиться» и скопировать диагностику", "เปิดหน้าจอแชร์ไม่ได้และคัดลอกการวินิจฉัยก็ไม่สำเร็จ");
    // ---- v0.1.30: check-history 전체/성공/실패 filter chips with counts, chip a11y, fallback error ----
    row("update_filter_all", "전체", "All", "全部", "すべて", "Все", "ทั้งหมด");
    row("update_filter_all_count", "전체 {1}", "All {1}", "全部 {1}", "すべて {1}", "Все {1}", "ทั้งหมด {1}");
    row("update_filter_ok_count", "성공 {1}", "OK {1}", "成功 {1}", "成功 {1}", "Успешно {1}", "สำเร็จ {1}");
    row("update_filter_fail_count", "실패 {1}", "Failed {1}", "失败 {1}", "失敗 {1}", "Ошибка {1}", "ล้มเหลว {1}");
    row("update_filter_empty_ok", "성공 기록이 없어요.", "No successful checks.", "没有成功记录。", "成功した確認はありません。", "Успешных проверок нет.", "ไม่มีการตรวจสอบที่สำเร็จ");
    row("update_filter_empty_fail", "실패 기록이 없어요.", "No failed checks.", "没有失败记录。", "失敗した確認はありません。", "Неудачных проверок нет.", "ไม่มีการตรวจสอบที่ล้มเหลว");
    row("a11y_chip_selected", "{1}, 선택됨", "{1}, selected", "{1}，已选中", "{1}、選択済み", "{1}, выбрано", "{1} เลือกแล้ว");
    row("update_error_unknown", "알 수 없는 오류", "Unknown error", "未知错误", "不明なエラー", "Неизвестная ошибка", "ข้อผิดพลาดที่ไม่รู้จัก");
    row("grp_update_failed", "v{1} · 확인 실패", "v{1} · check failed", "v{1} · 检查失败", "v{1} · 確認失敗", "v{1} · ошибка проверки", "v{1} · ตรวจสอบไม่สำเร็จ");
    row("update_never_checked", "아직 확인한 적이 없어요.", "Not checked yet.", "尚未检查。", "まだ確認していません。", "Ещё не проверялось.", "ยังไม่เคยตรวจสอบ");
    row("update_auto_caption", "앱을 열 때 새 버전을 자동으로 확인해요. 오프라인·403이면 조용히 넘어가요.", "Automatically checks for a new version when the app opens. Offline or 403 responses are skipped silently.", "打开应用时自动检查新版本。离线或 403 会直接跳过。", "アプリを開くと新しい版を自動で確認します。オフラインや 403 はそのままスキップします。", "При открытии приложения автоматически проверяет новую версию. Офлайн или 403 просто пропускаются.", "เปิดแอปแล้วจะตรวจหาเวอร์ชันใหม่อัตโนมัติ หากออฟไลน์หรือ 403 จะข้ามไปเงียบ ๆ");
    row("update_perm_caption", "요청 권한은 4개예요: 인터넷(INTERNET), 네트워크 상태(ACCESS_NETWORK_STATE), 진동(VIBRATE), 알 수 없는 앱 설치(REQUEST_INSTALL_PACKAGES). 다른 권한은 요청하지 않아요.", "4 permissions are requested: INTERNET, network state (ACCESS_NETWORK_STATE), VIBRATE and install unknown apps (REQUEST_INSTALL_PACKAGES). No other permissions.", "共请求 4 个权限：INTERNET（网络）、ACCESS_NETWORK_STATE（网络状态）、VIBRATE（振动）、REQUEST_INSTALL_PACKAGES（安装未知应用）。不请求其他权限。", "要求する権限は 4 つです: INTERNET、ACCESS_NETWORK_STATE（ネットワーク状態）、VIBRATE（振動）、REQUEST_INSTALL_PACKAGES（不明なアプリのインストール）。その他の権限は要求しません。", "Запрашиваются 4 разрешения: INTERNET, ACCESS_NETWORK_STATE (состояние сети), VIBRATE, REQUEST_INSTALL_PACKAGES (установка неизвестных приложений). Других разрешений нет.", "ขอสิทธิ์ 4 รายการ: INTERNET, ACCESS_NETWORK_STATE (สถานะเครือข่าย), VIBRATE (สั่น), REQUEST_INSTALL_PACKAGES (ติดตั้งแอปที่ไม่รู้จัก) ไม่ขอสิทธิ์อื่น");
    row("update_dialog_title", "새 버전 {1} 사용 가능", "Version {1} available", "新版本 {1} 可用", "新しいバージョン {1} が利用可能", "Доступна версия {1}", "มีเวอร์ชัน {1} ให้ใช้งาน");
    row("update_dialog_current", "현재 버전 {1} → 새 버전 {2}", "Current {1} → new {2}", "当前 {1} → 新 {2}", "現在 {1} → 新 {2}", "Сейчас {1} → новая {2}", "ปัจจุบัน {1} → ใหม่ {2}");
    row("update_later", "나중에", "Later", "稍后", "あとで", "Позже", "ภายหลัง");
    row("update_now", "업데이트", "Update", "更新", "更新する", "Обновить", "อัปเดต");
    row("update_downloading", "업데이트 다운로드 중…", "Downloading the update…", "正在下载更新…", "アップデートをダウンロード中…", "Загрузка обновления…", "กำลังดาวน์โหลดอัปเดต…");
    row("update_download_failed", "다운로드 실패: {1}", "Download failed: {1}", "下载失败：{1}", "ダウンロード失敗: {1}", "Ошибка загрузки: {1}", "ดาวน์โหลดไม่สำเร็จ: {1}");
    row("update_sha_failed", "다운로드한 파일의 SHA-256이 일치하지 않아 설치를 중단했어요.", "SHA-256 of the downloaded file does not match, so installation was stopped.", "下载文件的 SHA-256 不匹配，已中止安装。", "ダウンロードしたファイルの SHA-256 が一致しないためインストールを中止しました。", "SHA-256 загруженного файла не совпадает — установка остановлена.", "ค่า SHA-256 ของไฟล์ที่ดาวน์โหลดไม่ตรงกัน จึงหยุดการติดตั้ง");
    row("update_install_ready", "SHA-256 확인 완료 — 설치 화면을 여는 중…", "SHA-256 verified — opening the install screen…", "SHA-256 校验完成 — 正在打开安装界面…", "SHA-256 確認済み — インストール画面を開いています…", "SHA-256 подтверждён — открываю экран установки…", "ตรวจ SHA-256 แล้ว — กำลังเปิดหน้าจอติดตั้ง…");
    row("update_install_failed", "설치 화면을 열지 못했어요. ({1})", "Could not open the install screen. ({1})", "无法打开安装界面。（{1}）", "インストール画面を開けませんでした。（{1}）", "Не удалось открыть экран установки. ({1})", "เปิดหน้าจอติดตั้งไม่สำเร็จ ({1})");
    row("update_permission_title", "알 수 없는 앱 설치 권한이 필요해요", "Install unknown apps permission is needed", "需要安装未知应用的权限", "不明なアプリのインストール権限が必要です", "Нужно разрешение на установку неизвестных приложений", "ต้องมีสิทธิ์ติดตั้งแอปที่ไม่รู้จัก");
    row("update_permission_body", "PadRemote가 업데이트 APK 설치 화면을 열려면 '알 수 없는 앱 설치'를 허용해 주세요. 허용한 뒤 PadRemote로 돌아오면 설치 화면을 이어서 열어요.", "Allow 'Install unknown apps' for PadRemote so it can open the update APK install screen. Return to PadRemote after allowing and the install screen continues.", "请为 PadRemote 允许“安装未知应用”，以便打开更新 APK 的安装界面。允许后返回 PadRemote 会继续打开安装界面。", "PadRemote が更新 APK のインストール画面を開くには「不明なアプリのインストール」を許可してください。許可後に PadRemote へ戻るとインストール画面を続けて開きます。", "Разрешите PadRemote «Установка неизвестных приложений», чтобы открыть экран установки обновления. Вернитесь в PadRemote после разрешения — экран установки откроется автоматически.", "อนุญาต 'ติดตั้งแอปที่ไม่รู้จัก' ให้ PadRemote เพื่อเปิดหน้าจอติดตั้ง APK อัปเดต เมื่ออนุญาตแล้วกลับมาที่ PadRemote จะเปิดหน้าจอติดตั้งต่อให้");
    row("update_open_settings", "설정 열기", "Open settings", "打开设置", "設定を開く", "Открыть настройки", "เปิดการตั้งค่า");
    row("update_permission_caption", "태블릿 설정에서 PadRemote의 '알 수 없는 앱 설치'를 허용한 뒤 PadRemote로 돌아오세요.", "Allow 'Install unknown apps' for PadRemote in tablet settings, then return to PadRemote.", "请在平板设置中允许 PadRemote 的“安装未知应用”，然后返回 PadRemote。", "タブレットの設定で PadRemote の「不明なアプリのインストール」を許可してから PadRemote に戻ってください。", "Разрешите PadRemote «Установка неизвестных приложений» в настройках планшета и вернитесь в PadRemote.", "อนุญาต 'ติดตั้งแอปที่ไม่รู้จัก' ของ PadRemote ในการตั้งค่าแท็บเล็ตแล้วกลับมาที่ PadRemote");
    row("update_ready_caption", "내려받은 업데이트: {1}", "Downloaded update: {1}", "已下载的更新：{1}", "ダウンロード済みの更新: {1}", "Загруженное обновление: {1}", "อัปเดตที่ดาวน์โหลดแล้ว: {1}");
    row("update_sha_ok_caption", "SHA-256 일치: {1}", "SHA-256 matches: {1}", "SHA-256 一致：{1}", "SHA-256 一致: {1}", "SHA-256 совпадает: {1}", "SHA-256 ตรงกัน: {1}");
    row("update_install_btn", "설치 화면 열기", "Open install screen", "打开安装界面", "インストール画面を開く", "Открыть экран установки", "เปิดหน้าจอติดตั้ง");
    row("update_install_card_btn", "업데이트 설치 ({1})", "Install update ({1})", "安装更新（{1}）", "アップデートをインストール（{1}）", "Установить обновление ({1})", "ติดตั้งอัปเดต ({1})");
    row("update_no_apk", "내려받은 업데이트 파일이 없어요. 다시 확인해 주세요.", "The downloaded update file is missing. Please check again.", "已下载的更新文件不存在，请重新检查。", "ダウンロード済みの更新ファイルがありません。もう一度確認してください。", "Загруженный файл обновления отсутствует. Проверьте снова.", "ไม่พบไฟล์อัปเดตที่ดาวน์โหลดไว้ โปรดตรวจสอบอีกครั้ง");
    row("update_signer_title", "서명키가 달라 덮어쓸 수 없어요", "Can't update in place — different signing key", "签名密钥不同，无法覆盖安装", "署名キーが異なるため上書きできません", "Другой ключ подписи — обновить поверх нельзя", "คีย์ลงนามต่างกัน จึงติดตั้งทับไม่ได้");
    row("update_signer_body", "지금 설치된 PadRemote는 다른 서명키로 서명된 버전이에요. 이 업데이트는 그 위에 덮어쓸 수 없어요. 기존 PadRemote를 삭제한 뒤 다시 설치해 주세요. (삭제하면 저장한 PC 프로필이 사라지니 먼저 백업을 내보내 두세요.)", "The PadRemote installed now was signed with a different key, so this update cannot overwrite it. Uninstall PadRemote, then install this update. (Uninstalling removes saved PC profiles — export a backup first.)", "当前安装的 PadRemote 是用其他签名密钥签名的版本，此更新无法覆盖安装。请先卸载原有 PadRemote，再重新安装。（卸载会清除已保存的 PC 配置，请先导出备份。）", "現在インストールされている PadRemote は別の署名キーで署名されているため、この更新は上書きできません。既存の PadRemote をアンインストールしてから入れ直してください。（アンインストールすると保存した PC プロフィールが消えるので、先にバックアップを書き出してください。）", "Установленный сейчас PadRemote подписан другим ключом, поэтому это обновление нельзя установить поверх. Удалите PadRemote и установите его заново. (При удалении сохранённые профили ПК исчезнут — сначала экспортируйте резервную копию.)", "PadRemote ที่ติดตั้งอยู่ตอนนี้ลงนามด้วยคีย์อื่น จึงไม่สามารถติดตั้งอัปเดตทับได้ กรุณาถอนการติดตั้ง PadRemote ก่อนแล้วติดตั้งใหม่ (การถอนจะลบโปรไฟล์ PC ที่บันทึกไว้ ขอให้ส่งออกไฟล์สำรองก่อน)");
    row("update_signer_app_info_btn", "앱 정보 열기(제거)", "Open App info (uninstall)", "打开应用信息（卸载）", "アプリ情報を開く（アンインストール）", "Открыть сведения о приложении (удалить)", "เปิดข้อมูลแอป (ถอนการติดตั้ง)");
    row("update_signer_install_anyway_btn", "그래도 설치 화면 열기", "Open install screen anyway", "仍要打开安装界面", "それでもインストール画面を開く", "Всё равно открыть экран установки", "เปิดหน้าจอติดตั้งต่อไป");

    // ---- v1.2: Liquid Glass transparency slider (v1.2.1: dock + card channels) ----
    row("glass_title", "Liquid Glass 투명도", "Liquid Glass transparency", "Liquid Glass 透明度", "Liquid Glass の透明度", "Прозрачность Liquid Glass", "ความโปร่งใสของ Liquid Glass");
    row("glass_summary", "하단 바와 카드의 투명도를 각각 따로 조절해요. 슬라이더는 서로 영향을 주지 않아요.", "Adjust the bottom bar and the cards separately. Each slider only changes its own surface.", "分别调节底部栏和卡片的透明度，两个滑块互不影响。", "下部バーとカードの透明度をそれぞれ別に調整できます。スライダーは互いに影響しません。", "Настраивайте прозрачность нижней панели и карточек отдельно — ползунки не влияют друг на друга.", "ปรับความโปร่งใสของแถบด้านล่างและการ์ดแยกจากกัน แต่ละแถบเลื่อนไม่กระทบกัน");
    row("glass_level_label", "투명도", "Transparency", "透明度", "透明度", "Прозрачность", "ความโปร่งใส");
    row("glass_dock_label", "하단 바(독) 투명도", "Bottom bar (dock) transparency", "底部栏（程序坞）透明度", "下部バー（ドック）の透明度", "Прозрачность нижней панели (док)", "ความโปร่งใสของแถบด้านล่าง");
    row("glass_card_label", "카드 투명도", "Card transparency", "卡片透明度", "カードの透明度", "Прозрачность карточек", "ความโปร่งใสของการ์ด");
    row("glass_endpoint_opaque", "0% · 불투명", "0% · opaque", "0% · 不透明", "0% · 不透明", "0% · непрозрачно", "0% · ทึบแสง");
    row("glass_endpoint_clear", "100% · 가장 투명", "100% · clearest", "100% · 最透明", "100% · 最も透明", "100% · прозрачно", "100% · โปร่งใส");
    row("glass_caption", "드래그하면 해당 유리에 바로 반영되고 자동 저장돼요. 100%면 뒤 내용이 맑게 비쳐요. 카드는 0~25%를 권장해요.", "Changes apply to that glass right away and are saved automatically. At 100% what's behind shows through clearly. 0–25% is recommended for cards.", "拖动时立即反映到对应的玻璃并自动保存。100% 时后面的内容清晰透出。卡片建议 0~25%。", "ドラッグするとそのガラスにすぐ反映され自動保存されます。100% では後ろの内容がクリアに透けます。カードは 0〜25% がおすすめです。", "Изменения сразу применяются к нужному стеклу и сохраняются автоматически. При 100 % фон просвечивает чётко. Для карточек рекомендуется 0–25 %.", "ลากแล้วเห็นผลบนกระจกนั้นทันทีและบันทึกอัตโนมัติ ที่ 100% เนื้อหาด้านหลังจะโปร่งใสชัดเจน แนะนำ 0–25% สำหรับการ์ด");
    row("a11y_glass_slider", "Liquid Glass 투명도 {1}, 슬라이더로 조절", "Liquid Glass transparency {1}, adjust with the slider", "Liquid Glass 透明度 {1}，用滑块调节", "Liquid Glass の透明度 {1}、スライダーで調整", "Прозрачность Liquid Glass {1}, регулируйте ползунком", "ความโปร่งใสของ Liquid Glass {1} ปรับด้วยแถบเลื่อน");
    row("a11y_glass_value", "현재 투명도 {1}", "Current transparency {1}", "当前透明度 {1}", "現在の透明度 {1}", "Текущая прозрачность {1}", "ความโปร่งใสปัจจุบัน {1}");
    row("a11y_glass_dock_slider", "하단 바 투명도 {1}, 슬라이더로 조절", "Bottom bar transparency {1}, adjust with the slider", "底部栏透明度 {1}，用滑块调节", "下部バーの透明度 {1}、スライダーで調整", "Прозрачность нижней панели {1}, регулируйте ползунком", "ความโปร่งใสของแถบด้านล่าง {1} ปรับด้วยแถบเลื่อน");
    row("a11y_glass_dock_value", "현재 하단 바 투명도 {1}", "Current bottom bar transparency {1}", "当前底部栏透明度 {1}", "現在の下部バー透明度 {1}", "Текущая прозрачность нижней панели {1}", "ความโปร่งใสของแถบด้านล่างปัจจุบัน {1}");
    row("a11y_glass_card_slider", "카드 투명도 {1}, 슬라이더로 조절", "Card transparency {1}, adjust with the slider", "卡片透明度 {1}，用滑块调节", "カードの透明度 {1}、スライダーで調整", "Прозрачность карточек {1}, регулируйте ползунком", "ความโปร่งใสของการ์ด {1} ปรับด้วยแถบเลื่อน");
    row("a11y_glass_card_value", "현재 카드 투명도 {1}", "Current card transparency {1}", "当前卡片透明度 {1}", "現在のカード透明度 {1}", "Текущая прозрачность карточек {1}", "ความโปร่งใสของการ์ดปัจจุบัน {1}");

    // ---- v1.2: background settings shortcuts (PadRemote only) ----
    row("bg_title", "백그라운드 설정", "Background settings", "后台设置", "バックグラウンド設定", "Фоновые настройки", "การตั้งค่าเบื้องหลัง");
    row("bg_summary", "Breeno 로그 감시가 백그라운드에서 꺼지지 않도록 ColorOS의 배터리 최적화와 자동 시작 설정을 바로 열어요.", "Open ColorOS's battery optimisation and auto-start settings right away so the Breeno log watcher keeps running in the background.", "直接打开 ColorOS 的电池优化和自启动设置，让 Breeno 日志监视在后台不被关闭。", "Breeno ログ監視がバックグラウンドで止まらないよう、ColorOS のバッテリー最適化と自動起動の設定をすぐ開きます。", "Сразу открывайте настройки оптимизации батареи и автозапуска ColorOS, чтобы наблюдение за журналом Breeno не останавливалось в фоне.", "เปิดการตั้งค่าการปรับแบตเตอรี่และการเริ่มอัตโนมัติของ ColorOS ได้ทันที เพื่อให้ตัวเฝ้าดูบันทึก Breeno ทำงานเบื้องหลังต่อได้");
    row("bg_battery_btn", "배터리 최적화 제외 설정 열기", "Open battery optimisation exemption", "打开电池优化例外设置", "バッテリー最適化の除外設定を開く", "Открыть исключения оптимизации батареи", "เปิดการตั้งค่าการยกเว้นการปรับแบตเตอรี่");
    row("bg_autostart_btn", "자동 시작 · 백그라운드 활동 관리 열기", "Open auto-start & background activity", "打开自启动和后台活动管理", "自動起動・バックグラウンド動作の管理を開く", "Открыть автозапуск и фоновую активность", "เปิดการเริ่มอัตโนมัติและการทำงานเบื้องหลัง");
    row("bg_appinfo_btn", "앱 상세 정보 열기", "Open App info", "打开应用信息", "アプリ情報を開く", "Открыть сведения о приложении", "เปิดข้อมูลแอป");
    row("bg_battery_state_on", "배터리 최적화: 제외됨", "Battery optimisation: exempt", "电池优化：已豁免", "バッテリー最適化：除外済み", "Оптимизация батареи: исключено", "การปรับแบตเตอรี่: ยกเว้นแล้ว");
    row("bg_battery_state_off", "배터리 최적화: 제외 안 됨", "Battery optimisation: not exempt", "电池优化：未豁免", "バッテリー最適化：除外されていません", "Оптимизация батареи: не исключено", "การปรับแบตเตอรี่: ยังไม่ยกเว้น");
    row("bg_battery_state_unknown", "배터리 최적화 상태를 읽지 못했어요.", "Could not read the battery optimisation state.", "无法读取电池优化状态。", "バッテリー最適化の状態を読み取れませんでした。", "Не удалось прочитать состояние оптимизации батареи.", "อ่านสถานะการปรับแบตเตอรี่ไม่ได้");
    row("bg_fallback_toast", "이 기기에서 그 화면을 찾지 못해 앱 상세 정보를 열었어요. 여기서 배터리·자동 시작을 직접 허용해 주세요.", "That screen isn't available on this device, so App info was opened. Allow battery and auto-start settings there.", "此设备上没有该画面，已打开应用信息。请在此手动允许电池和自启动设置。", "この端末ではその画面が見つからないため、アプリ情報を開きました。ここでバッテリー・自動起動を直接許可してください。", "На этом устройстве нужный экран не найден — открыты сведения о приложении. Разрешите там работу в фоне и автозапуск вручную.", "ไม่พบหน้านั้นในเครื่องนี้ จึงเปิดข้อมูลแอปให้แล้ว กรุณาอนุญาตแบตเตอรี่และการเริ่มอัตโนมัติที่นี่");
    row("bg_open_failed", "설정 화면을 열지 못했어요. 태블릿 설정에서 PadRemote의 배터리·자동 시작을 직접 허용해 주세요.", "Could not open the settings screen. Allow battery and auto-start for PadRemote directly in tablet settings.", "无法打开设置界面。请在平板设置中直接允许 PadRemote 的电池和自启动。", "設定画面を開けませんでした。タブレット設定で PadRemote のバッテリー・自動起動を直接許可してください。", "Не удалось открыть экран настроек. Разрешите PadRemote батарею и автозапуск в настройках планшета.", "เปิดหน้าจอการตั้งค่าไม่ได้ กรุณาอนุญาตแบตเตอรี่และการเริ่มอัตโนมัติของ PadRemote ในการตั้งค่าแท็บเล็ต");
    row("bg_caption", "ColorOS는 앱을 닫으면 백그라운드 작업을 끊을 수 있어요. 두 설정을 모두 허용하면 감시가 더 안정적으로 유지돼요.", "ColorOS may cut background work when the app is closed. Allowing both settings keeps the watcher running more reliably.", "ColorOS 可能在应用关闭后中断后台任务。两项设置都允许后，监视会更稳定地保持运行。", "ColorOS はアプリを閉じるとバックグラウンド処理を止めることがあります。両方の設定を許可すると監視がより安定して続きます。", "ColorOS может прерывать фоновую работу после закрытия приложения. Если разрешить обе настройки, наблюдение будет стабильнее.", "ColorOS อาจตัดการทำงานเบื้องหลังเมื่อปิดแอป หากอนุญาตทั้งสองตั้งค่า ตัวเฝ้าดูจะทำงานต่อได้เสถียรยิ่งขึ้น");
    row("guide_tips_title", "오늘 실기기에서 확인된 필수 팁", "Must-know tips verified on a real device today", "今日实机确认的必备提示", "本日実機で確認した必須のヒント", "Обязательные советы, проверенные сегодня на реальном устройстве", "เคล็ดลับจำเป็นที่ยืนยันบนเครื่องจริงวันนี้");
    row("guide_tip_breeno_title", "1) Breeno가 '없음(삭제됨)'일 때 복구하기", "1) Recovering Breeno when it is 'Absent (removed)'", "1) Breeno 显示“不存在（已删除）”时如何恢复", "1) Breeno が「なし（削除済み）」のときの復旧", "1) Как восстановить Breeno, если он «нет (удалён)»", "1) กู้คืน Breeno เมื่อขึ้น 'ไม่มี (ถูกลบ)'");
    row("guide_tip_breeno_body", "Breeno(com.heytap.speechassist)가 삭제되어 하단 바 감지가 안 되면 PC에서 아래 두 명령을 차례로 실행하세요. 먼저 시스템에 내장된 앱을 되살리고, 삭제하지 말고 비활성화만 합니다.", "If Breeno (com.heytap.speechassist) was removed and bottom-bar detection does not work, run these two commands in order on a PC. The first restores the built-in app; the second only disables it (never uninstall it).", "如果 Breeno（com.heytap.speechassist）被删除导致底部导航栏检测失效，请在 PC 上依次运行以下两条命令：先恢复系统内置应用，再只停用而不卸载。", "Breeno（com.heytap.speechassist）が削除されて下部バーの検知が動かない場合は、PC で次の 2 つのコマンドを順に実行してください。まず内蔵アプリを復元し、削除せず無効化だけにします。", "Если Breeno (com.heytap.speechassist) удалён и обнаружение нижней панели не работает, выполните на ПК две команды по порядку: первая восстанавливает встроенное приложение, вторая только отключает его (не удаляйте).", "หาก Breeno (com.heytap.speechassist) ถูกลบจนการตรวจแถบด้านล่างไม่ทำงาน ให้รันสองคำสั่งนี้ตามลำดับบน PC คำสั่งแรกกู้แอปในระบบ คำสั่งที่สองเพียงปิดใช้งาน (ห้ามลบ)");
    row("guide_tip_breeno_cmd1", "adb shell cmd package install-existing com.heytap.speechassist", "adb shell cmd package install-existing com.heytap.speechassist", "adb shell cmd package install-existing com.heytap.speechassist", "adb shell cmd package install-existing com.heytap.speechassist", "adb shell cmd package install-existing com.heytap.speechassist", "adb shell cmd package install-existing com.heytap.speechassist");
    row("guide_tip_breeno_cmd2", "adb shell pm disable-user --user 0 com.heytap.speechassist", "adb shell pm disable-user --user 0 com.heytap.speechassist", "adb shell pm disable-user --user 0 com.heytap.speechassist", "adb shell pm disable-user --user 0 com.heytap.speechassist", "adb shell pm disable-user --user 0 com.heytap.speechassist", "adb shell pm disable-user --user 0 com.heytap.speechassist");
    row("guide_tip_copy_btn", "명령 복사", "Copy command", "复制命令", "コマンドをコピー", "Копировать команду", "คัดลอกคำสั่ง");
    row("guide_tip_copied_toast", "명령을 복사했어요.", "Command copied.", "已复制命令。", "コマンドをコピーしました。", "Команда скопирована.", "คัดลอกคำสั่งแล้ว");
    row("guide_tip_copy_failed", "복사하지 못했어요.", "Could not copy.", "复制失败。", "コピーできませんでした。", "Не удалось скопировать.", "คัดลอกไม่สำเร็จ");
    row("guide_tip_gesture_title", "2) 하단 바가 무반응이면 제스처 가이드 바 설정 ON", "2) If the bottom bar does nothing, turn ON the gesture guide bar setting", "2) 底部导航栏无反应时，开启手势引导栏设置", "2) 下部バーが無反応ならジェスチャーガイドバー設定を ON", "2) Если нижняя панель не реагирует, включите настройку жестовой панели", "2) หากแถบด้านล่างไม่ตอบสนอง ให้เปิดการตั้งค่าแถบแนะนำท่าทาง");
    row("guide_tip_gesture_body", "태블릿 설정 → 시스템 탐색 → 제스처 → '제스처 가이드 바를 길게 눌러 Breeno 활성화'를 켜야 해요. 이게 꺼져 있으면 Breeno가 비활성(disabled-user)이어도 로그가 찍히지 않아 하단 바가 무반응이에요.", "Tablet Settings → System navigation → Gestures → turn ON 'Touch and hold gesture guide bar to activate Breeno'. If this is off, no log is written even when Breeno is disabled (disabled-user), so the bottom bar does nothing.", "平板设置 → 系统导航 → 手势 → 开启“长按手势引导栏以激活 Breeno”。若此项关闭，即使 Breeno 已停用（disabled-user），日志也不会输出，底部导航栏毫无反应。", "タブレット設定 → システムナビゲーション → ジェスチャー → 「ジェスチャーガイドバーを長押しして Breeno を有効化」を ON にします。これがオフだと Breeno が無効（disabled-user）でもログが出力されず、下部バーが無反応になります。", "Настройки планшета → Системная навигация → Жесты → включите «Долгое нажатие на панель жестов для запуска Breeno». Если выключено, журнал не пишется даже при отключённом Breeno (disabled-user), и нижняя панель не реагирует.", "การตั้งค่าแท็บเล็ต → ระบบนำทาง → ท่าทาง → เปิด 'กดแถบแนะนำท่าทางค้างเพื่อเปิด Breeno' หากปิดอยู่ แม้ Breeno จะถูกปิดใช้งาน (disabled-user) ก็จะไม่มีบันทึก ทำให้แถบด้านล่างไม่ตอบสนอง");
    row("app_tagline", "PC 트랙패드 · 리모컨", "PC trackpad · remote", "PC 触控板 · 遥控器", "PC トラックパッド · リモコン", "Трекпад · пульт для ПК", "แทร็กแพด · รีโมท PC");
    row("app_summary", "같은 Wi-Fi의 PC를 트랙패드, 미디어, 클립보드·링크 전송, 전원 제어로 다뤄요.", "Control your PC on the same Wi-Fi: trackpad, media, clipboard/link share and power.", "在同一 Wi‑Fi 下操控 PC：触控板、媒体、剪贴板/链接传输和电源。", "同じ Wi‑Fi の PC をトラックパッド、メディア、クリップボード・リンク送信、電源で操作します。", "Управляйте ПК в той же Wi‑Fi: трекпад, медиа, буфер/ссылки и питание.", "ควบคุม PC ใน Wi‑Fi เดียวกัน: แทร็กแพด มีเดีย คลิปบอร์ด/ลิงก์ และพลังงาน");
    row("footer_credit", " · GPL-3.0-only · UI 참고: wolfdate25/ember", " · GPL-3.0-only · UI reference: wolfdate25/ember", " · GPL-3.0-only · UI 参考：wolfdate25/ember", " · GPL-3.0-only · UI 参考: wolfdate25/ember", " · GPL-3.0-only · UI: wolfdate25/ember", " · GPL-3.0-only · UI อ้างอิง: wolfdate25/ember");
    row("tab_pad", "트랙패드", "Trackpad", "触控板", "トラックパッド", "Трекпад", "แทร็กแพด");
    row("tab_media", "미디어 · 전송", "Media · Share", "媒体 · 传输", "メディア · 送信", "Медиа · Передача", "มีเดีย · ส่งต่อ");
    row("tab_settings", "연결 · 설정", "Connect · Settings", "连接 · 设置", "接続 · 設定", "Подключение · Настройки", "เชื่อมต่อ · ตั้งค่า");
    row("tab_bar_desc", "하단 탭 이동 — 좌우로 끌거나 눌러서 탭 전환", "Bottom tabs — drag sideways or tap to switch", "底部标签栏 — 左右拖动或点按切换", "下部タブ — 左右にドラッグまたはタップで切替", "Нижние вкладки — проведите в сторону или нажмите", "แถบแท็บด้านล่าง — ลากซ้ายขวาหรือแตะเพื่อสลับ");
    row("more_details", "자세히 보기", "More", "详细信息", "詳細を見る", "Подробнее", "ดูเพิ่มเติม");
    row("more_profiles", "저장된 PC", "Saved PCs", "已保存的电脑", "保存済みの PC", "Сохранённые ПК", "คอมพิวเตอร์ที่บันทึกไว้");
    row("pad_title", "트랙패드", "Trackpad", "触控板", "トラックパッド", "Трекпад", "แทร็กแพด");
    row("pad_summary", "한 손가락으로 커서 이동, 한 번 탭은 좌클릭, 두 손가락은 스크롤·우클릭이에요.", "One finger moves the cursor, a tap is a left click, two fingers scroll and right-click.", "单指移动光标，轻点左键，双指滚动和右键。", "1 本指でカーソル移動、タップで左クリック、2 本指でスクロールと右クリック。", "Один палец двигает курсор, тап — левый клик, два пальца — прокрутка и правый клик.", "นิ้วเดียวย้ายเคอร์เซอร์ แตะคือคลิกซ้าย สองนิ้วเลื่อนและคลิกขวา");
    row("pad_hint_connected", "손가락으로 움직이세요", "Drag your finger here", "在这里滑动手指", "ここで指を動かしてください", "Проводите пальцем здесь", "ลากนิ้วตรงนี้");
    row("pad_hint_disconnected", "먼저 연결 · 설정에서 PC를 연결하세요", "Connect to your PC in Connect · Settings first", "请先在“连接 · 设置”中连接 PC", "先に「接続 · 設定」で PC に接続してください", "Сначала подключите ПК в разделе «Подключение · Настройки»", "ก่อนอื่นเชื่อมต่อ PC ใน เชื่อมต่อ · ตั้งค่า");
    row("pad_btn_left", "좌클릭", "Left click", "左键", "左クリック", "Левый клик", "คลิกซ้าย");
    row("pad_btn_scroll", "스크롤", "Scroll", "滚动", "スクロール", "Прокрутка", "เลื่อน");
    row("pad_btn_right", "우클릭", "Right click", "右键", "右クリック", "Правый клик", "คลิกขวา");
    row("pad_scroll_on_toast", "스크롤 모드 켜짐 — 한 손가락으로 스크롤해요.", "Scroll mode on — one finger now scrolls.", "滚动模式开启——单指现在滚动。", "スクロールモード ON — 1 本指でスクロールします。", "Режим прокрутки вкл. — теперь один палец прокручивает.", "โหมดเลื่อนเปิด — นิ้วเดียวเลื่อนจอ");
    row("pad_scroll_off_toast", "스크롤 모드 꺼짐 — 한 손가락으로 커서를 움직여요.", "Scroll mode off — one finger moves the cursor.", "滚动模式关闭——单指移动光标。", "スクロールモード OFF — 1 本指でカーソルを移動します。", "Режим прокрутки выкл. — один палец двигает курсор.", "โหมดเลื่อนปิด — นิ้วเดียวย้ายเคอร์เซอร์");
    row("pad_draglock_title", "드래그 잠금", "Drag lock", "拖动锁定", "ドラッグロック", "Фиксация перетаскивания", "ล็อกการลาก");
    row("pad_draglock_caption", "켜면 왼쪽 버튼을 누른 상태로 유지해 끌어 놓기(드래그)가 돼요. 놓기를 마치면 꺼 주세요.", "When on, the left button stays held so you can drag. Turn it off when done.", "开启后左键保持按下，可拖放。完成后请关闭。", "オンにすると左ボタンを押したままにするのでドラッグできます。終わったらオフに。", "Если вкл., левая кнопка остаётся зажатой для перетаскивания. Выключите после.", "เมื่อเปิด ปุ่มซ้ายจะถูกกดค้างไว้เพื่อลาก ปิดเมื่อเสร็จ");
    row("pad_drag_on_toast", "드래그 잠금 켜짐 — 왼쪽 버튼을 누른 상태예요.", "Drag lock on — left button is held down.", "拖动锁定开启——左键保持按下。", "ドラッグロック ON — 左ボタンを押したままです。", "Фиксация вкл. — левая кнопка зажата.", "ล็อกการลากเปิด — ปุ่มซ้ายถูกกดค้าง");
    row("pad_drag_off_toast", "드래그 잠금 꺼짐 — 왼쪽 버튼을 놓았어요.", "Drag lock off — left button released.", "拖动锁定关闭——已松开左键。", "ドラッグロック OFF — 左ボタンを離しました。", "Фиксация выкл. — левая кнопка отпущена.", "ล็อกการลากปิด — ปล่อยปุ่มซ้ายแล้ว");
    row("pad_sens_disclosure", "감도 조절", "Sensitivity", "灵敏度调节", "感度調整", "Чувствительность", "ปรับความไว");
    row("pad_not_connected_toast", "PC에 연결되어 있지 않아요. 연결 · 설정에서 연결하세요.", "Not connected to your PC. Connect in Connect · Settings.", "尚未连接 PC，请在“连接 · 设置”中连接。", "PC に接続されていません。「接続 · 設定」で接続してください。", "Нет подключения к ПК. Подключитесь в разделе «Подключение · Настройки».", "ยังไม่เชื่อมต่อ PC เชื่อมต่อใน เชื่อมต่อ · ตั้งค่า");
    row("pad_connection_unknown", "미확인", "Not checked", "未确认", "未確認", "Не проверено", "ยังไม่ตรวจ");
    row("pad_connection_off", "연결 안 됨", "Disconnected", "未连接", "未接続", "Нет подключения", "ไม่ได้เชื่อมต่อ");
    row("pad_tap_to_settings", "눌러서 연결 설정 열기", "Tap to open connection settings", "点按打开连接设置", "タップして接続設定を開く", "Нажмите, чтобы открыть настройки подключения", "แตะเพื่อเปิดการตั้งค่าการเชื่อมต่อ");
    row("pad_pc_name", "PC: {1}", "PC: {1}", "PC：{1}", "PC: {1}", "ПК: {1}", "PC: {1}");
    row("pad_ping_ms", "{1}ms", "{1} ms", "{1} ms", "{1} ms", "{1} мс", "{1} ms");
    row("pad_auto_reconnecting", "다시 연결 시도 중…", "Reconnecting…", "正在重新连接…", "再接続を試行中…", "Переподключение…", "กำลังเชื่อมต่อใหม่…");
    row("pad_unauthorized_hint", "토큰이 올바르지 않음 — 눌러서 연결 설정 열기", "Token is not valid — tap to open connection settings", "令牌不正确 — 点按打开连接设置", "トークンが正しくありません — タップして接続設定を開く", "Неверный токен — нажмите, чтобы открыть настройки подключения", "โทเคนไม่ถูกต้อง — แตะเพื่อเปิดการตั้งค่าการเชื่อมต่อ");
    row("pad_a11y_canvas", "트랙패드 터치 영역", "Trackpad touch area", "触控板触摸区域", "トラックパッドのタッチ領域", "Сенсорная область трекпада", "พื้นที่สัมผัสแทร็กแพด");
    row("media_title", "미디어 · 전송", "Media · Share", "媒体 · 传输", "メディア · 送信", "Медиа · Передача", "มีเดีย · ส่งต่อ");
    row("media_summary", "미디어 재생, 볼륨, 클립보드·링크 전송, 키보드, PC 전원을 한곳에서 다뤄요.", "Media playback, volume, clipboard & link share, keyboard and PC power in one place.", "媒体播放、音量、剪贴板与链接传输、键盘和 PC 电源集中在这里。", "メディア再生、音量、クリップボード・リンク送信、キーボード、PC 電源をひとまとめに。", "Воспроизведение, громкость, буфер и ссылки, клавиатура и питание ПК — в одном месте.", "เล่นมีเดีย ระดับเสียง คลิปบอร์ดและลิงก์ คีย์บอร์ด และพลังงาน PC รวมที่เดียว");
    row("media_sec_title", "미디어 제어", "Media controls", "媒体控制", "メディア操作", "Управление медиа", "ควบคุมมีเดีย");
    row("media_sec_summary", "재생 중인 앱의 이전 / 재생·일시정지 / 다음.", "Previous / play-pause / next for the app that is playing.", "正在播放的应用：上一首 / 播放·暂停 / 下一首。", "再生中のアプリの前へ / 再生・一時停止 / 次へ。", "Пред. / плей-пауза / след. для играющего приложения.", "ก่อนหน้า / เล่น-หยุด / ถัดไป สำหรับแอปที่กำลังเล่น");
    row("media_prev", "이전", "Previous", "上一首", "前へ", "Пред.", "ก่อนหน้า");
    row("media_play_pause", "재생 · 일시정지", "Play · Pause", "播放 · 暂停", "再生・一時停止", "Плей · Пауза", "เล่น · หยุด");
    row("media_next", "다음", "Next", "下一首", "次へ", "След.", "ถัดไป");
    row("media_stop", "정지", "Stop", "停止", "停止", "Стоп", "หยุด");
    row("vol_sec_title", "볼륨", "Volume", "音量", "音量", "Громкость", "ระดับเสียง");
    row("vol_sec_summary", "음소거와 볼륨 조절. 슬라이더는 PC 볼륨 키를 단계적으로 눌러요.", "Mute and volume. The slider steps the PC volume keys.", "静音与音量。滑块会逐步按下 PC 音量键。", "ミュートと音量。スライダーは PC の音量キーを段階的に押します。", "Без звука и громкость. Ползунок пошагово нажимает клавиши громкости ПК.", "ปิดเสียงและระดับเสียง แถบเลื่อนจะกดปุ่มระดับเสียงของ PC ทีละขั้น");
    row("vol_mute", "음소거", "Mute", "静音", "ミュート", "Без звука", "ปิดเสียง");
    row("vol_down", "−", "−", "−", "−", "−", "−");
    row("vol_up", "+", "+", "+", "+", "+", "+");
    row("vol_slider_a11y", "PC 볼륨 {1}%", "PC volume {1}%", "PC 音量 {1}%", "PC 音量 {1}%", "Громкость ПК {1}%", "ระดับเสียง PC {1}%");
    row("clip_sec_title", "클립보드 · 링크 전송", "Clipboard · link share", "剪贴板 · 链接传输", "クリップボード · リンク送信", "Буфер · ссылки", "คลิปบอร์ด · แชร์ลิงก์");
    row("clip_sec_summary", "텍스트나 링크를 PC로 보내고, PC 클립보드를 가져오거나 링크를 PC 브라우저에서 바로 열어요.", "Send text or links to the PC, fetch the PC clipboard, or open a link straight in the PC browser.", "把文字或链接发送到 PC，获取 PC 剪贴板，或在 PC 浏览器中直接打开链接。", "テキストやリンクを PC に送り、PC のクリップボードを取得し、リンクを PC のブラウザーで直接開きます。", "Отправляйте текст или ссылки на ПК, забирайте буфер ПК и открывайте ссылки прямо в браузере ПК.", "ส่งข้อความหรือลิงก์ไปยัง PC ดึงคลิปบอร์ดจาก PC หรือเปิดลิงก์ในเบราว์เซอร์ของ PC");
    row("clip_input_hint", "PC로 보낼 텍스트나 링크", "Text or link to send to the PC", "要发送到 PC 的文字或链接", "PC に送るテキストまたはリンク", "Текст или ссылка для отправки на ПК", "ข้อความหรือลิงก์ที่จะส่งไป PC");
    row("clip_send_btn", "PC로 보내기", "Send to PC", "发送到 PC", "PC に送る", "Отправить на ПК", "ส่งไปยัง PC");
    row("clip_open_btn", "PC에서 바로 열기(URL)", "Open on PC (URL)", "在 PC 上打开（URL）", "PC で開く（URL）", "Открыть на ПК (URL)", "เปิดบน PC (URL)");
    row("clip_get_btn", "PC 클립보드 가져오기", "Fetch PC clipboard", "获取 PC 剪贴板", "PC のクリップボードを取得", "Получить буфер ПК", "ดึงคลิปบอร์ด PC");
    row("clip_history_title", "최근 보낸 항목", "Recently sent", "最近发送", "最近送った項目", "Отправленное ранее", "รายการที่ส่งล่าสุด");
    row("clip_history_empty", "아직 보낸 항목이 없어요.", "Nothing sent yet.", "还没有发送过内容。", "まだ送信した項目はありません。", "Пока ничего не отправляли.", "ยังไม่มีรายการที่ส่ง");
    row("clip_sent_toast", "PC 클립보드로 보냈어요.", "Sent to the PC clipboard.", "已发送到 PC 剪贴板。", "PC のクリップボードに送りました。", "Отправлено в буфер ПК.", "ส่งไปยังคลิปบอร์ด PC แล้ว");
    row("clip_got_toast", "PC 클립보드를 가져왔어요. 앱 클립보드에도 복사했어요.", "Fetched the PC clipboard and copied it to this device too.", "已获取 PC 剪贴板，并复制到本机剪贴板。", "PC のクリップボードを取得し、この端末にもコピーしました。", "Буфер ПК получен и скопирован на это устройство.", "ดึงคลิปบอร์ด PC แล้วและคัดลอกไว้ในเครื่องนี้ด้วย");
    row("clip_got_empty", "PC 클립보드가 비어 있어요.", "The PC clipboard is empty.", "PC 剪贴板是空的。", "PC のクリップボードは空です。", "Буфер ПК пуст.", "คลิปบอร์ด PC ว่างเปล่า");
    row("clip_open_toast", "PC 기본 브라우저에서 열었어요.", "Opened in the PC's default browser.", "已在 PC 默认浏览器中打开。", "PC の既定のブラウザーで開きました。", "Открыто в браузере ПК по умолчанию.", "เปิดในเบราว์เซอร์เริ่มต้นของ PC แล้ว");
    row("clip_invalid_url", "http:// 또는 https:// 주소만 PC에서 열 수 있어요.", "Only http:// or https:// addresses can be opened on the PC.", "只能在 PC 上打开 http:// 或 https:// 地址。", "PC で開けるのは http:// または https:// のアドレスだけです。", "На ПК можно открыть только адреса http:// или https://.", "เปิดบน PC ได้เฉพาะที่อยู่ http:// หรือ https:// เท่านั้น");
    row("clip_empty_input", "보낼 텍스트를 먼저 입력하세요.", "Type some text to send first.", "请先输入要发送的文字。", "送るテキストを先に入力してください。", "Сначала введите текст.", "กรุณาพิมพ์ข้อความที่จะส่งก่อน");
    row("clip_history_item_a11y", "{1}, 눌러서 입력창에 불러오기", "{1}, tap to put in the text box", "{1}，点按载入输入框", "{1}、タップして入力欄へ", "{1}, нажмите, чтобы вставить в поле", "{1} แตะเพื่อใส่ในช่องข้อความ");
    row("clip_sec_overline", "CLIPBOARD · LINK", "CLIPBOARD · LINK", "CLIPBOARD · LINK", "CLIPBOARD · LINK", "CLIPBOARD · LINK", "CLIPBOARD · LINK");
    row("key_sec_title", "키보드 · 단축키", "Keyboard · shortcuts", "键盘 · 快捷键", "キーボード · ショートカット", "Клавиатура · горячие клавиши", "คีย์บอร์ด · ทางลัด");
    row("key_sec_summary", "텍스트를 입력하거나 자주 쓰는 키와 단축키를 보내요.", "Type text or send common keys and shortcuts.", "输入文字，或发送常用按键和快捷键。", "テキストを入力したり、よく使うキーやショートカットを送ります。", "Введите текст или отправьте частые клавиши и сочетания.", "พิมพ์ข้อความหรือส่งปุ่มและทางลัดที่ใช้บ่อย");
    row("key_input_hint", "PC에 입력할 텍스트", "Text to type on the PC", "要在 PC 上输入的文字", "PC に入力するテキスト", "Текст для ввода на ПК", "ข้อความที่จะพิมพ์บน PC");
    row("key_type_btn", "텍스트 전송", "Type text", "发送文字", "テキスト送信", "Ввести текст", "ส่งข้อความ");
    row("key_enter", "Enter", "Enter", "Enter", "Enter", "Enter", "Enter");
    row("key_esc", "Esc", "Esc", "Esc", "Esc", "Esc", "Esc");
    row("key_backspace", "Backspace", "Backspace", "Backspace", "Backspace", "Backspace", "Backspace");
    row("key_tab", "Tab", "Tab", "Tab", "Tab", "Tab", "Tab");
    row("key_win", "Win", "Win", "Win", "Win", "Win", "Win");
    row("key_alt_tab", "Alt+Tab", "Alt+Tab", "Alt+Tab", "Alt+Tab", "Alt+Tab", "Alt+Tab");
    row("key_ctrl_c", "Ctrl+C", "Ctrl+C", "Ctrl+C", "Ctrl+C", "Ctrl+C", "Ctrl+C");
    row("key_ctrl_v", "Ctrl+V", "Ctrl+V", "Ctrl+V", "Ctrl+V", "Ctrl+V", "Ctrl+V");
    row("key_ctrl_a", "Ctrl+A", "Ctrl+A", "Ctrl+A", "Ctrl+A", "Ctrl+A", "Ctrl+A");
    row("key_ctrl_z", "Ctrl+Z", "Ctrl+Z", "Ctrl+Z", "Ctrl+Z", "Ctrl+Z", "Ctrl+Z");
    row("key_up", "↑", "↑", "↑", "↑", "↑", "↑");
    row("key_down", "↓", "↓", "↓", "↓", "↓", "↓");
    row("key_left", "←", "←", "←", "←", "←", "←");
    row("key_right", "→", "→", "→", "→", "→", "→");
    row("key_show_desktop", "바탕 화면", "Desktop", "显示桌面", "デスクトップ", "Рабочий стол", "เดสก์ท็อป");
    row("key_f11", "F11 전체화면", "F11 fullscreen", "F11 全屏", "F11 全画面", "F11 во весь экран", "F11 เต็มจอ");
    row("key_ctrl_w", "Ctrl+W", "Ctrl+W", "Ctrl+W", "Ctrl+W", "Ctrl+W", "Ctrl+W");
    row("key_ctrl_shift_t", "Ctrl+Shift+T", "Ctrl+Shift+T", "Ctrl+Shift+T", "Ctrl+Shift+T", "Ctrl+Shift+T", "Ctrl+Shift+T");
    row("key_alt_f4", "Alt+F4", "Alt+F4", "Alt+F4", "Alt+F4", "Alt+F4", "Alt+F4");
    row("key_sent_toast", "PC로 보냈어요: {1}", "Sent to the PC: {1}", "已发送到 PC：{1}", "PC に送りました: {1}", "Отправлено на ПК: {1}", "ส่งไปยัง PC แล้ว: {1}");
    // ---- v0.1.13 shortcut presets (one-line preset bar + multi-monitor) ----
    row("preset_sec", "빠른 프리셋 — 누르면 바로 보내요. 길게 누르면 내 단축키 칩으로 고정", "Quick presets — tap to send; long-press to pin as a shortcut chip", "快速预设——点按立即发送，长按可设为快捷键芯片", "クイックプリセット — タップで送信、長押しでショートカットチップに固定", "Быстрые пресеты — нажмите, чтобы отправить; удерживайте, чтобы закрепить чипом", "พรีเซ็ตด่วน — แตะเพื่อส่ง กดค้างเพื่อปักเป็นชิปคีย์ลัด");
    row("preset_capture", "Win+Shift+S 캡처", "Win+Shift+S capture", "Win+Shift+S 截图", "Win+Shift+S キャプチャ", "Win+Shift+S снимок", "Win+Shift+S จับภาพ");
    row("preset_move_left", "Win+Shift+← 창 이동", "Win+Shift+← move window", "Win+Shift+← 移动窗口", "Win+Shift+← ウィンドウ移動", "Win+Shift+← перенести окно", "Win+Shift+← ย้ายหน้าต่าง");
    row("preset_move_right", "Win+Shift+→ 창 이동", "Win+Shift+→ move window", "Win+Shift+→ 移动窗口", "Win+Shift+→ ウィンドウ移動", "Win+Shift+→ перенести окно", "Win+Shift+→ ย้ายหน้าต่าง");
    row("preset_screen_mode", "Win+P 화면 모드", "Win+P display mode", "Win+P 显示模式", "Win+P 表示モード", "Win+P режим экрана", "Win+P โหมดหน้าจอ");
    row("preset_monitor_sec", "멀티 모니터 — 현재 창을 다른 모니터로 보내거나 화면 모드를 바꿔요", "Multi-monitor — send the active window to another monitor or change the display mode", "多显示器——把当前窗口移到其他显示器或切换显示模式", "マルチモニター — 現在のウィンドウを別のモニターへ送る、表示モードを切り替える", "Несколько мониторов — отправьте активное окно на другой монитор или смените режим экрана", "หลายจอ — ส่งหน้าต่างปัจจุบันไปจออื่นหรือเปลี่ยนโหมดหน้าจอ");
    row("preset_monitor_hint", "Win+Shift+←/→: 현재 창을 왼쪽/오른쪽 모니터로 이동 · Win+P: 복제 / 확장 / 두 번째 화면 전환", "Win+Shift+←/→: move the active window to the left/right monitor · Win+P: duplicate / extend / second screen", "Win+Shift+←/→：把当前窗口移到左/右显示器 · Win+P：复制 / 扩展 / 第二屏幕", "Win+Shift+←/→: 現在のウィンドウを左/右のモニターへ · Win+P: 複製 / 拡張 / セカンドスクリーン", "Win+Shift+←/→: перенести окно на левый/правый монитор · Win+P: дублирование / расширение / второй экран", "Win+Shift+←/→: ย้ายหน้าต่างไปจอซ้าย/ขวา · Win+P: ทำซ้ำ / ขยาย / จอที่สอง");
    row("power_sec_title", "PC 전원", "PC power", "PC 电源", "PC 電源", "Питание ПК", "พลังงาน PC");
    row("power_sec_summary", "화면만 끄거나 잠그고, 재시작·종료는 확인 창을 거쳐요.", "Lock or turn off the screen; restart and shutdown ask for confirmation.", "可锁定或关闭屏幕；重启和关机需要确认。", "画面のロックやオフ、再起動・シャットダウンは確認画面を経ます。", "Блокировка или выключение экрана; перезагрузка и выключение — с подтверждением.", "ล็อกหรือปิดหน้าจอ ส่วนรีสตาร์ทและปิดเครื่องจะถามยืนยัน");
    row("power_lock", "화면 잠금", "Lock", "锁定屏幕", "画面ロック", "Блокировка", "ล็อกหน้าจอ");
    row("power_screen_off", "화면 끄기", "Screen off", "关闭屏幕", "画面オフ", "Выключить экран", "ปิดหน้าจอ");
    row("power_sleep", "절전", "Sleep", "睡眠", "スリープ", "Спящий режим", "โหมดสลีป");
    row("power_restart", "재시작", "Restart", "重启", "再起動", "Перезагрузка", "รีสตาร์ท");
    row("power_shutdown", "종료", "Shut down", "关机", "シャットダウン", "Выключение", "ปิดเครื่อง");
    row("power_confirm_restart_title", "PC를 재시작할까요?", "Restart the PC?", "要重启 PC 吗？", "PC を再起動しますか？", "Перезагрузить ПК?", "รีสตาร์ท PC หรือไม่");
    row("power_confirm_shutdown_title", "PC를 종료할까요?", "Shut down the PC?", "要关闭 PC 吗？", "PC をシャットダウンしますか？", "Выключить ПК?", "ปิดเครื่อง PC หรือไม่");
    row("power_confirm_body", "저장하지 않은 작업이 사라질 수 있어요. 계속하려면 [확인]을 누르세요.", "Unsaved work may be lost. Tap Confirm to continue.", "未保存的工作可能会丢失。点按“确认”继续。", "保存していない作業は失われる可能性があります。続けるには [確認] を押してください。", "Несохранённая работа может быть потеряна. Нажмите «Подтвердить», чтобы продолжить.", "งานที่ยังไม่บันทึกอาจหายไป กด ยืนยัน เพื่อดำเนินการต่อ");
    row("power_confirm_ok", "확인", "Confirm", "确认", "確認", "Подтвердить", "ยืนยัน");
    row("power_cancel", "취소", "Cancel", "取消", "キャンセル", "Отмена", "ยกเลิก");
    row("power_sent_toast", "PC에 보냈어요: {1}", "Sent to the PC: {1}", "已发送到 PC：{1}", "PC に送りました: {1}", "Отправлено на ПК: {1}", "ส่งไปยัง PC แล้ว: {1}");
    row("settings_title", "연결 · 설정", "Connect · Settings", "连接 · 设置", "接続 · 設定", "Подключение · Настройки", "เชื่อมต่อ · ตั้งค่า");
    row("settings_summary", "그룹을 눌러 펼치세요 — PC 연결, 트랙패드, 테마, 리퀴드 글래스, 언어, 아이콘, 업데이트, 앱 정보.", "Tap a group to expand — PC connection, trackpad, theme, Liquid Glass, language, icon, update, app info.", "点按分组展开 — 连接 PC、触控板、主题、Liquid Glass、语言、图标、更新、应用信息。", "グループをタップして開く — PC 接続、トラックパッド、テーマ、Liquid Glass、言語、アイコン、更新、アプリ情報。", "Нажмите на группу, чтобы раскрыть — ПК, трекпад, тема, Liquid Glass, язык, значок, обновление, о приложении.", "แตะกลุ่มเพื่อขยาย — การเชื่อมต่อ PC, แทร็กแพด, ธีม, Liquid Glass, ภาษา, ไอคอน, อัปเดต, ข้อมูลแอป");
    row("conn_sec_title", "PC 연결", "PC connection", "连接 PC", "PC 接続", "Подключение к ПК", "เชื่อมต่อ PC");
    row("conn_sec_summary", "PC 서버 화면에 표시된 IP·포트·토큰을 입력하세요. 페어링 URL을 통째로 붙여넣어도 돼요.", "Enter the IP, port and token shown on the PC server screen. You can also paste the whole pairing URL.", "输入 PC 服务器屏幕显示的 IP、端口和令牌，也可直接粘贴配对 URL。", "PC サーバー画面に表示された IP・ポート・トークンを入力します。ペアリング URL を丸ごと貼り付けても構いません。", "Введите IP, порт и токен с экрана сервера ПК. Можно вставить всю ссылку привязки.", "ป้อน IP พอร์ต และโทเคนที่แสดงบนหน้าจอเซิร์ฟเวอร์ PC หรือวาง URL จับคู่ทั้งบรรทัดก็ได้");
    row("conn_host_hint", "PC IP (예: 192.168.0.12)", "PC IP (e.g. 192.168.0.12)", "PC IP（例如 192.168.0.12）", "PC の IP（例: 192.168.0.12）", "IP ПК (напр. 192.168.0.12)", "IP ของ PC (เช่น 192.168.0.12)");
    row("conn_port_hint", "포트 (기본 8765)", "Port (default 8765)", "端口（默认 8765）", "ポート（既定 8765）", "Порт (по умолчанию 8765)", "พอร์ต (ค่าเริ่มต้น 8765)");
    row("conn_token_hint", "페어링 토큰 또는 6자리 코드", "Pairing token or 6-digit code", "配对令牌或 6 位代码", "ペアリングトークン または 6 桁コード", "Токен привязки или 6-значный код", "โทเคนจับคู่หรือรหัส 6 หลัก");
    row("conn_connect", "연결", "Connect", "连接", "接続", "Подключить", "เชื่อมต่อ");
    row("conn_disconnect", "해제", "Disconnect", "断开", "切断", "Отключить", "ตัดการเชื่อมต่อ");
    row("conn_test", "연결 테스트", "Test connection", "测试连接", "接続テスト", "Проверить подключение", "ทดสอบการเชื่อมต่อ");
    row("conn_copy_cmd", "PC 서버 실행 명령 복사", "Copy PC server command", "复制 PC 服务器运行命令", "PC サーバー起動コマンドをコピー", "Копировать команду запуска сервера", "คัดลอกคำสั่งรันเซิร์ฟเวอร์ PC");
    row("conn_status_label", "상태", "Status", "状态", "状態", "Состояние", "สถานะ");
    row("conn_status_on", "연결됨", "Connected", "已连接", "接続済み", "Подключено", "เชื่อมต่อแล้ว");
    row("conn_status_on_ms", "연결됨 · {1}ms", "Connected · {1}ms", "已连接 · {1}ms", "接続済み · {1}ms", "Подключено · {1} мс", "เชื่อมต่อแล้ว · {1}ms");
    row("conn_status_off", "끊김", "Disconnected", "已断开", "切断", "Отключено", "ตัดการเชื่อมต่อ");
    row("conn_status_unauthorized", "토큰 확인 필요", "Check token", "请检查令牌", "トークンを確認", "Проверьте токен", "ตรวจสอบโทเคน");
    row("conn_status_unknown", "미확인", "Not checked", "未确认", "未確認", "Не проверено", "ยังไม่ตรวจ");
    row("conn_caption_trusted", "신뢰하는 집 Wi-Fi에서만 쓰세요. 공유기 포트 포워딩으로 인터넷에 열지 마세요.", "Use it only on trusted home Wi-Fi. Never expose it to the internet with router port forwarding.", "仅在可信的家庭 Wi‑Fi 中使用。切勿通过路由器端口转发暴露到互联网。", "信頼できる自宅 Wi‑Fi でのみ使ってください。ルーターのポート転送でインターネットに公開しないでください。", "Только в доверенной домашней Wi‑Fi. Не открывайте доступ из интернета через проброс портов.", "ใช้เฉพาะ Wi‑Fi บ้านที่เชื่อถือได้ อย่าเปิดสู่อินเทอร์เน็ตด้วยการ forward พอร์ตเราเตอร์");
    row("conn_caption_lan_warn", "입력한 주소가 공용 IP예요. 같은 Wi-Fi의 사설 IP(192.168.x.x 등)를 권장해요.", "That address is a public IP. Use the private IP on your Wi‑Fi (e.g. 192.168.x.x) instead.", "该地址是公网 IP。建议使用同一 Wi‑Fi 下的内网 IP（如 192.168.x.x）。", "入力したアドレスはグローバル IP です。同じ Wi‑Fi のプライベート IP（192.168.x.x など）を推奨します。", "Это публичный IP. Используйте частный IP в своей Wi‑Fi (напр. 192.168.x.x).", "ที่อยู่นี้เป็น IP สาธารณะ แนะนำให้ใช้ IP ภายใน Wi‑Fi เดียวกัน (เช่น 192.168.x.x)");
    row("conn_connected_toast", "PC에 연결됐어요: {1}", "Connected to {1}", "已连接到 {1}", "{1} に接続しました", "Подключено к {1}", "เชื่อมต่อกับ {1} แล้ว");
    row("conn_reconnected_toast", "PC에 다시 연결됐어요.", "Reconnected to the PC.", "已重新连接到 PC。", "PC に再接続しました。", "Подключение к ПК восстановлено.", "เชื่อมต่อ PC ใหม่แล้ว");
    row("conn_disconnected_toast", "연결을 해제했어요.", "Disconnected.", "已断开连接。", "接続を解除しました。", "Отключено.", "ตัดการเชื่อมต่อแล้ว");
    row("conn_test_ok", "연결 테스트 성공: {1} (v{2})", "Connection test OK: {1} (v{2})", "连接测试成功：{1}（v{2}）", "接続テスト成功: {1} (v{2})", "Проверка подключения успешна: {1} (v{2})", "ทดสอบการเชื่อมต่อสำเร็จ: {1} (v{2})");
    row("conn_test_fail", "연결 실패: {1}", "Connection failed: {1}", "连接失败：{1}", "接続失敗: {1}", "Ошибка подключения: {1}", "เชื่อมต่อไม่สำเร็จ: {1}");
    row("conn_err_host", "PC IP 주소를 확인하세요.", "Check the PC IP address.", "请检查 PC IP 地址。", "PC の IP アドレスを確認してください。", "Проверьте IP-адрес ПК.", "ตรวจสอบที่อยู่ IP ของ PC");
    row("conn_err_token", "페어링 토큰을 입력하세요. PC 서버 화면에서 확인할 수 있어요.", "Enter the pairing token shown on the PC server screen.", "请输入配对令牌，可在 PC 服务器屏幕上查看。", "ペアリングトークンを入力してください。PC サーバー画面で確認できます。", "Введите токен привязки с экрана сервера ПК.", "ป้อนโทเคนจับคู่ที่แสดงบนหน้าจอเซิร์ฟเวอร์ PC");
    row("conn_cmd_copied", "명령을 복사했어요: {1}", "Command copied: {1}", "已复制命令：{1}", "コマンドをコピーしました: {1}", "Команда скопирована: {1}", "คัดลอกคำสั่งแล้ว: {1}");
    row("conn_copied_toast", "복사했어요.", "Copied.", "已复制。", "コピーしました。", "Скопировано.", "คัดลอกแล้ว");
    row("conn_copy_failed", "복사하지 못했어요.", "Could not copy.", "复制失败。", "コピーできませんでした。", "Не удалось скопировать.", "คัดลอกไม่สำเร็จ");
    // v0.1.4: copy buttons flip to this short confirmation after a successful copy (all 6 languages).
    row("copy_done_label", "✓ 복사됨", "✓ Copied", "✓ 已复制", "✓ コピーしました", "✓ Скопировано", "✓ คัดลอกแล้ว");
    row("err_timeout", "PC 응답 시간 초과", "PC did not respond in time", "PC 响应超时", "PC の応答がタイムアウト", "ПК не ответил вовремя", "PC ไม่ตอบสนองในเวลา");
    row("err_refused", "PC 서버에 연결할 수 없음", "Cannot reach the PC server", "无法连接 PC 服务器", "PC サーバーに接続できません", "Не удалось связаться с сервером ПК", "เชื่อมต่อเซิร์ฟเวอร์ PC ไม่ได้");
    row("err_unknown_host", "PC 주소를 찾을 수 없음", "PC address not found", "找不到 PC 地址", "PC のアドレスが見つかりません", "Адрес ПК не найден", "ไม่พบที่อยู่ PC");
    row("err_network", "네트워크 오류", "Network error", "网络错误", "ネットワークエラー", "Ошибка сети", "ข้อผิดพลาดเครือข่าย");
    row("err_unauthorized", "토큰이 올바르지 않음", "Token is not valid", "令牌不正确", "トークンが正しくありません", "Неверный токен", "โทเคนไม่ถูกต้อง");
    row("err_not_found", "PC 서버 버전이 다름", "PC server version mismatch", "PC 服务器版本不一致", "PC サーバーのバージョンが違います", "Версия сервера ПК не совпадает", "เวอร์ชันเซิร์ฟเวอร์ PC ไม่ตรงกัน");
    row("err_http", "PC 서버 오류 ({1})", "PC server error ({1})", "PC 服务器错误（{1}）", "PC サーバーエラー ({1})", "Ошибка сервера ПК ({1})", "เซิร์ฟเวอร์ PC ผิดพลาด ({1})");
    row("err_bad_reply", "PC 응답을 읽지 못함", "Could not read the PC reply", "无法读取 PC 响应", "PC の応答を読み取れません", "Не удалось прочитать ответ ПК", "อ่านการตอบกลับจาก PC ไม่ได้");
    row("err_not_configured", "PC 연결 정보를 먼저 입력하세요", "Enter the PC connection details first", "请先输入 PC 连接信息", "先に PC 接続情報を入力してください", "Сначала укажите данные подключения", "กรุณาป้อนข้อมูลการเชื่อมต่อ PC ก่อน");
    row("padset_sec_title", "트랙패드 동작", "Trackpad behaviour", "触控板行为", "トラックパッドの動作", "Поведение трекпада", "การทำงานของแทร็กแพด");
    row("padset_sec_summary", "커서·스크롤 감도와 탭 클릭, 자연 스크롤, 햅틱 피드백.", "Cursor and scroll sensitivity, tap click, natural scroll and haptics.", "光标与滚动灵敏度、轻点点击、自然滚动和触感反馈。", "カーソル・スクロール感度、タップクリック、自然スクロール、触覚フィードバック。", "Чувствительность курсора и прокрутки, клик по тапу, естественная прокрутка и виброотклик.", "ความไวเคอร์เซอร์และการเลื่อน คลิกด้วยการแตะ เลื่อนแบบธรรมชาติ และการสั่น");
    row("padset_cursor_label", "커서 감도", "Cursor sensitivity", "光标灵敏度", "カーソル感度", "Чувствительность курсора", "ความไวเคอร์เซอร์");
    row("padset_scroll_label", "스크롤 감도", "Scroll sensitivity", "滚动灵敏度", "スクロール感度", "Чувствительность прокрутки", "ความไวการเลื่อน");
    row("padset_tap_title", "탭 클릭", "Tap click", "轻点点击", "タップクリック", "Клик по тапу", "คลิกด้วยการแตะ");
    row("padset_tap_caption", "트랙패드를 한 번 탭하면 좌클릭, 두 번 탭하면 더블클릭.", "Tap once for a left click, twice for a double click.", "轻点一次左键，轻点两次双击。", "1 回タップで左クリック、2 回でダブルクリック。", "Один тап — левый клик, два — двойной клик.", "แตะครั้งเดียวคลิกซ้าย แตะสองครั้งคลิกสองครั้ง");
    row("padset_natural_title", "자연 스크롤", "Natural scroll", "自然滚动", "自然スクロール", "Естественная прокрутка", "เลื่อนแบบธรรมชาติ");
    row("padset_natural_caption", "끄면 일반 마우스 휠처럼 손가락을 움직인 방향의 반대로 스크롤해요.", "Off scrolls opposite to the finger, like a classic mouse wheel.", "关闭时像传统鼠标滚轮一样反向滚动。", "オフにすると従来のマウスホイールのように指と逆方向にスクロールします。", "Выкл. — прокрутка как у обычного колеса мыши, в обратную сторону.", "ปิดแล้วจะเลื่อนสวนทางกับนิ้วเหมือนล้อเมาส์ทั่วไป");
    row("padset_haptics_title", "햅틱 피드백", "Haptic feedback", "触感反馈", "触覚フィードバック", "Виброотклик", "การสั่นสะเทือน");
    row("padset_haptics_caption", "탭·버튼을 누를 때 짧게 진동해요.", "A short vibration on taps and buttons.", "点按和按键时短促振动。", "タップやボタンで短く振動します。", "Короткая вибрация при тапах и кнопках.", "สั่นสั้น ๆ เมื่อแตะและกดปุ่ม");
    row("padset_keep_awake_title", "연결 중 화면 켜짐 유지", "Keep screen on while connected", "连接时保持屏幕常亮", "接続中は画面を点灯", "Не выключать экран при подключении", "คงหน้าจอเปิดไว้ขณะเชื่อมต่อ");
    row("padset_keep_awake_caption", "PC에 연결된 동안 화면이 꺼지지 않아요. 연결을 끊거나 앱을 떠나면 원래대로 돌아와요.", "The screen stays on while connected to the PC; it returns to normal when you disconnect or leave the app.", "连接 PC 期间屏幕不会熄灭；断开连接或离开应用后恢复正常。", "PC 接続中は画面が消えません。切断するかアプリを離れると元に戻ります。", "Пока есть подключение к ПК, экран не гаснет; при отключении или уходе из приложения всё возвращается.", "หน้าจอจะไม่ดับขณะเชื่อมต่อกับ PC และกลับเป็นปกติเมื่อตัดการเชื่อมต่อหรือออกจากแอป");
    row("padset_slow", "느리게", "Slow", "慢", "遅い", "Медленно", "ช้า");
    row("padset_fast", "빠르게", "Fast", "快", "速い", "Быстро", "เร็ว");
    row("padset_cursor_a11y", "커서 감도 {1}%", "Cursor sensitivity {1}%", "光标灵敏度 {1}%", "カーソル感度 {1}%", "Чувствительность курсора {1}%", "ความไวเคอร์เซอร์ {1}%");
    row("padset_scroll_a11y", "스크롤 감도 {1}%", "Scroll sensitivity {1}%", "滚动灵敏度 {1}%", "スクロール感度 {1}%", "Чувствительность прокрутки {1}%", "ความไวการเลื่อน {1}%");
    row("icon_classic", "클래식 리모트", "Classic remote", "经典遥控", "クラシックリモコン", "Классический пульт", "รีโมทคลาสสิก");
    row("icon_dark", "모노 다크", "Mono dark", "单色深色", "モノダーク", "Моно тёмный", "โมโนมืด");
    row("icon_light", "미니멀 화이트", "Minimal white", "极简白", "ミニマルホワイト", "Минимал белый", "มินิมอลขาว");
    row("icon_cursor", "커서 포인트", "Cursor point", "光标指针", "カーソルポイント", "Курсор", "เคอร์เซอร์");
    row("icon_media", "미디어 컨트롤", "Media control", "媒体控制", "メディア操作", "Медиа", "มีเดีย");
    row("icon_summary", "런처 아이콘 5가지 중 하나를 고르면 바로 적용되고 앱 안 로고도 함께 바뀌어요.", "Pick one of five launcher icons — it applies at once and the in-app logo follows.", "从 5 个启动图标中选择一个，立即生效并同步应用内标志。", "5 つのランチャーアイコンから選ぶとすぐに適用され、アプリ内ロゴも変わります。", "Выберите один из пяти значков — он применится сразу, и логотип в приложении тоже сменится.", "เลือกไอคอนแอป 1 ใน 5 จะมีผลทันทีและโลโก้ในแอปเปลี่ยนตาม");
    row("update_title", "앱 업데이트", "App update", "应用更新", "アプリの更新", "Обновление приложения", "อัปเดตแอป");
    row("update_summary", "GitHub WaraGe/PadRemote의 새 버전을 확인하고 SHA-256 검증 후 설치해요.", "Checks GitHub WaraGe/PadRemote for a new version, verifies SHA-256, then installs.", "检查 GitHub WaraGe/PadRemote 的新版本，验证 SHA-256 后安装。", "GitHub WaraGe/PadRemote の新バージョンを確認し、SHA-256 を検証してからインストールします。", "Проверяет новые версии в GitHub WaraGe/PadRemote, сверяет SHA-256 и устанавливает.", "ตรวจเวอร์ชันใหม่ใน GitHub WaraGe/PadRemote ตรวจ SHA-256 แล้วติดตั้ง");

    // ---- v0.0.4: modifier lock, quick chips, per profile last status, WOL guidance, 429 ----
    row("time_just", "방금 전", "just now", "刚刚", "たった今", "только что", "เมื่อสักครู่");
    row("time_min", "{1}분 전", "{1} min ago", "{1} 分钟前", "{1} 分前", "{1} мин назад", "{1} นาทีที่แล้ว");
    row("time_hour", "{1}시간 전", "{1} h ago", "{1} 小时前", "{1} 時間前", "{1} ч назад", "{1} ชั่วโมงที่แล้ว");
    row("time_day", "{1}일 전", "{1} d ago", "{1} 天前", "{1} 日前", "{1} дн. назад", "{1} วันที่แล้ว");
    row("conn_last_ok", "마지막 성공: {1}", "Last success: {1}", "上次成功：{1}", "最後の成功: {1}", "Последний успех: {1}", "สำเร็จล่าสุด: {1}");
    row("conn_last_never", "아직 연결 기록이 없어요.", "No connection recorded yet.", "尚无连接记录。", "まだ接続履歴がありません。", "Подключений ещё не было.", "ยังไม่มีประวัติการเชื่อมต่อ");
    row("conn_last_fail", "아직 성공 기록이 없어요. 마지막 시도 실패: {1}", "Never connected yet. Last attempt failed: {1}", "尚无成功记录。上次尝试失败：{1}", "成功履歴がまだありません。最後の試行は失敗: {1}", "Успешных подключений ещё не было. Последняя попытка не удалась: {1}", "ยังไม่เคยสำเร็จ ครั้งล่าสุดล้มเหลว: {1}");
    row("profile_status_ok", "{1} 연결됨", "{1} connected", "{1} 已连接", "{1} 接続済み", "{1} подключён", "{1} เชื่อมต่อแล้ว");
    row("profile_status_fail", "{1} 연결 실패", "{1} connection failed", "{1} 连接失败", "{1} 接続失敗", "{1} не удалось подключиться", "{1} เชื่อมต่อไม่สำเร็จ");
    row("err_too_many", "시도가 너무 많아요. 잠시 후 다시 시도하세요.", "Too many attempts. Try again in a moment.", "尝试次数过多，请稍后再试。", "試行回数が多すぎます。少し待ってから再試行してください。", "Слишком много попыток. Повторите чуть позже.", "พยายามหลายครั้งเกินไป โปรดลองอีกครั้งในภายหลัง");
    row("keylock_caption", "수정 키 잠금 — Ctrl·Shift·Alt·Win을 켠 뒤 키를 누르면 조합 단축키로 보내요. 한 번 보내면 자동으로 풀려요.", "Modifier lock — turn on Ctrl, Shift, Alt or Win, then press a key to send that combo. It clears after one key.", "修饰键锁定——开启 Ctrl·Shift·Alt·Win 后按一个键，就会发送组合快捷键，发送一次后自动清除。", "修飾キーロック — Ctrl·Shift·Alt·Win をオンにしてからキーを押すと組み合わせショートカットとして送信します。1 回送ると自動で解除されます。", "Фиксация модификаторов — включите Ctrl, Shift, Alt или Win и нажмите клавишу, чтобы отправить сочетание. После одной отправки сбрасывается.", "ล็อกปุ่ม modifiers — เปิด Ctrl·Shift·Alt·Win แล้วกดปุ่มเพื่อส่งเป็นคีย์ลัด จะปลดเองหลังส่งหนึ่งครั้ง");
    row("keylock_none", "수정 키 잠금 꺼짐", "Modifier lock off", "修饰键锁定关闭", "修飾キーロック オフ", "Фиксация модификаторов выкл.", "ล็อกปุ่ม modifiers ปิดอยู่");
    row("keylock_active", "{1} 잠금 — 다음 키와 함께 보내요", "{1} armed — sent with the next key", "{1} 已锁定——与下一个键一起发送", "{1} をロック中 — 次のキーと一緒に送信", "{1} зафиксирован — отправится вместе со следующей клавишей", "ล็อก {1} อยู่ — จะส่งพร้อมปุ่มถัดไป");
    row("keylock_clear", "잠금 해제", "Release", "解除锁定", "ロック解除", "Снять фиксацию", "ปลดล็อก");
    row("keylock_released_toast", "수정 키 잠금을 풀고 PC의 고착 키를 해제했어요", "Modifier lock cleared and stuck keys on the PC were released", "已解除修饰键锁定并释放 PC 上卡住的按键", "修飾キーロックを解除し、PC に残った押しっぱなしのキーを解放しました", "Фиксация снята, зажатые клавиши на ПК отпущены", "ปลดล็อกแล้วและปล่อยปุ่มที่ค้างอยู่บน PC แล้ว");
    row("keylock_mod_a11y", "{1} 잠금, {2}", "{1} modifier, {2}", "{1} 修饰键，{2}", "{1} 修飾キー、{2}", "Модификатор {1}, {2}", "ปุ่ม {1}, {2}");
    row("keylock_letters", "문자 키 (A–Z · 0–9)", "Letter keys (A–Z · 0–9)", "字母键（A–Z · 0–9）", "文字キー (A–Z · 0–9)", "Буквенные клавиши (A–Z · 0–9)", "ปุ่มตัวอักษร (A–Z · 0–9)");
    row("keylock_letters_caption", "잠금이 켜져 있으면 Ctrl+A 같은 조합으로, 꺼져 있으면 글자만 입력돼요.", "With a lock on, a key sends a combo like Ctrl+A; with it off, the character is typed.", "锁定时发送 Ctrl+A 之类的组合；未锁定时只输入字符。", "ロック中は Ctrl+A のような組み合わせ、オフなら文字だけを入力します。", "С фиксацией клавиша отправляет сочетание вроде Ctrl+A, без неё — просто символ.", "เมื่อล็อกจะส่งเป็นคีย์ลัดเช่น Ctrl+A ถ้าปิดจะพิมพ์ตัวอักษรอย่างเดียว");
    row("key_ctrl_s", "Ctrl+S", "Ctrl+S", "Ctrl+S", "Ctrl+S", "Ctrl+S", "Ctrl+S");
    row("a11y_chip_url", "{1} URL 칩, 눌러서 PC에서 열기, 길게 눌러 삭제", "{1} URL chip, tap to open on the PC, long-press to delete", "{1} URL 芯片，点按在 PC 上打开，长按删除", "{1} URL チップ、タップで PC で開く、長押しで削除", "URL-чип {1}, нажмите, чтобы открыть на ПК, удерживайте — удалить", "ชิป URL {1} แตะเพื่อเปิดบน PC กดค้างเพื่อลบ");
    row("a11y_chip_key", "{1} 단축키 칩, 눌러서 전송, 길게 눌러 삭제", "{1} shortcut chip, tap to send, long-press to delete", "{1} 快捷键芯片，点按发送，长按删除", "{1} ショートカットチップ、タップで送信、長押しで削除", "Чип-сочетание {1}, нажмите для отправки, удерживайте — удалить", "ชิปคีย์ลัด {1} แตะเพื่อส่ง กดค้างเพื่อลบ");
    row("chips_key_dup_toast", "이미 저장된 단축키예요", "That shortcut is already saved", "该快捷键已保存", "すでに保存されているショートカットです", "Это сочетание уже сохранено", "บันทึกคีย์ลัดนี้ไว้แล้ว");
    row("chips_url_sec", "빠른 URL 칩", "Quick URL chips", "快捷 URL 芯片", "クイック URL チップ", "Быстрые URL-чипы", "ชิป URL ด่วน");
    row("chips_url_empty", "아직 URL 칩이 없어요.", "No URL chips yet.", "还没有 URL 芯片。", "まだ URL チップがありません。", "URL-чипов пока нет.", "ยังไม่มีชิป URL");
    row("chips_url_add_btn", "현재 입력을 URL 칩으로 저장", "Save input as URL chip", "将当前输入保存为 URL 芯片", "今の入力を URL チップとして保存", "Сохранить ввод как URL-чип", "บันทึกข้อความปัจจุบันเป็นชิป URL");
    row("chips_url_label_title", "URL 칩 이름", "URL chip name", "URL 芯片名称", "URL チップ名", "Название URL-чипа", "ชื่อชิป URL");
    row("chips_url_label_hint", "예: 유튜브, 회사 메일", "e.g. YouTube, Work mail", "例如：YouTube、公司邮箱", "例: YouTube、会社メール", "напр. YouTube, рабочая почта", "เช่น YouTube, อีเมลบริษัท");
    row("chips_url_added_toast", "URL 칩을 저장했어요: {1}", "URL chip saved: {1}", "已保存 URL 芯片：{1}", "URL チップを保存しました: {1}", "URL-чип сохранён: {1}", "บันทึกชิป URL แล้ว: {1}");
    row("chips_url_invalid_toast", "http:// 또는 https:// 주소만 칩으로 저장할 수 있어요", "Only http:// or https:// addresses can be saved as a chip", "只能将 http:// 或 https:// 地址保存为芯片", "http:// または https:// のアドレスだけチップに保存できます", "Чипом можно сохранить только адрес http:// или https://", "บันทึกเป็นชิปได้เฉพาะที่อยู่ http:// หรือ https:// เท่านั้น");
    row("chips_url_dup_toast", "이미 저장된 주소예요", "That address is already saved", "该地址已保存", "すでに保存されているアドレスです", "Этот адрес уже сохранён", "บันทึกที่อยู่นี้ไว้แล้ว");
    row("chips_full_toast", "칩은 최대 8개까지 저장할 수 있어요", "You can save up to 8 chips", "最多可保存 8 个芯片", "チップは最大 8 個まで保存できます", "Можно сохранить до 8 чипов", "บันทึกชิปได้สูงสุด 8 รายการ");
    row("chips_deleted_toast", "칩을 삭제했어요: {1}", "Chip deleted: {1}", "已删除芯片：{1}", "チップを削除しました: {1}", "Чип удалён: {1}", "ลบชิปแล้ว: {1}");
    row("chips_delete_title", "칩을 삭제할까요?", "Delete this chip?", "删除该芯片？", "チップを削除しますか？", "Удалить чип?", "ลบชิปนี้ไหม");
    row("chips_delete_body", "'{1}' 칩을 삭제해요.", "The '{1}' chip will be removed.", "将删除“{1}”芯片。", "「{1}」チップを削除します。", "Чип «{1}» будет удалён.", "จะลบชิป '{1}'");
    row("chips_key_sec", "내 단축키 칩", "My shortcut chips", "我的快捷键芯片", "マイショートカットチップ", "Мои чипы-сочетания", "ชิปคีย์ลัดของฉัน");
    row("chips_key_empty", "아직 단축키 칩이 없어요. 키를 길게 누르면 추가돼요.", "No shortcut chips yet. Long-press a key to add one.", "还没有快捷键芯片。长按按键即可添加。", "まだショートカットチップがありません。キーを長押しで追加できます。", "Чипов-сочетаний пока нет. Удерживайте клавишу, чтобы добавить.", "ยังไม่มีชิปคีย์ลัด กดปุ่มค้างไว้เพื่อเพิ่ม");
    row("chips_key_added_toast", "단축키 칩을 추가했어요: {1}", "Shortcut chip added: {1}", "已添加快捷键芯片：{1}", "ショートカットチップを追加しました: {1}", "Чип-сочетание добавлен: {1}", "เพิ่มชิปคีย์ลัดแล้ว: {1}");
    row("chips_key_hint", "키를 길게 누르면 칩으로 추가되고, 칩을 길게 누르면 삭제돼요.", "Long-press a key to pin it as a chip; long-press a chip to delete it.", "长按按键可设为芯片，长按芯片可删除。", "キーを長押しでチップに追加、チップを長押しで削除です。", "Удерживайте клавишу, чтобы добавить её чипом, и чип — чтобы удалить.", "กดปุ่มค้างเพื่อเพิ่มเป็นชิป และกดชิปค้างเพื่อลบ");
    row("chips_url_hint", "칩을 누르면 PC 브라우저에서 바로 열어요. 길게 누르면 삭제돼요.", "Tap a chip to open it in the PC browser; long-press to delete.", "点按芯片在 PC 浏览器中打开，长按删除。", "チップをタップすると PC のブラウザで開きます。長押しで削除。", "Нажмите на чип, чтобы открыть его в браузере ПК; удерживайте — удалить.", "แตะชิปเพื่อเปิดในเบราว์เซอร์ PC กดค้างเพื่อลบ");
    // v0.1.15: pinned shortcut chip management — one-glance order/count, one-tap unpin, reset all.
    row("chips_key_status", "고정한 단축키 {1}/{2} · 순서: {3}", "Pinned shortcuts {1}/{2} · order: {3}", "已固定快捷键 {1}/{2} · 顺序：{3}", "固定したショートカット {1}/{2} · 順番: {3}", "Закреплённые сочетания {1}/{2} · порядок: {3}", "คีย์ลัดที่ปักไว้ {1}/{2} · ลำดับ: {3}");
    row("chips_key_edit_btn", "칩 편집 (원탭 해제)", "Edit chips (one-tap unpin)", "编辑芯片（点按解除）", "チップ編集 (タップで解除)", "Правка чипов (снять одним нажатием)", "แก้ไขชิป (แตะเพื่อยกเลิกการปัก)");
    row("chips_key_edit_done", "편집 끝내기", "Done editing", "完成编辑", "編集を終える", "Завершить правку", "แก้ไขเสร็จ");
    row("chips_key_edit_hint", "칩을 누르면 바로 해제돼요. 길게 누르면 확인 창으로 지울 수 있어요.", "Tap a chip to unpin it right away. Long-press still asks for confirmation.", "点按芯片即可立即解除。长按仍会弹出确认窗口。", "チップをタップするとすぐ外れます。長押しなら確認画面から削除できます。", "Нажмите на чип, чтобы сразу снять его. Удерживание по-прежнему спрашивает подтверждение.", "แตะชิปเพื่อยกเลิกการปักทันที กดค้างยังถามยืนยันก่อนลบ");
    row("chips_key_remove_a11y", "{1} 고정 해제", "Unpin {1}", "解除固定 {1}", "{1} の固定を解除", "Снять закрепление {1}", "ยกเลิกการปัก {1}");
    row("chips_key_removed_toast", "단축키 칩을 해제했어요: {1}", "Shortcut chip unpinned: {1}", "已解除快捷键芯片：{1}", "ショートカットチップを外しました: {1}", "Чип-сочетание снят: {1}", "ยกเลิกการปักชิปคีย์ลัดแล้ว: {1}");
    row("chips_reset_btn", "전체 초기화", "Reset all", "全部重置", "すべて初期化", "Сбросить все", "รีเซ็ตทั้งหมด");
    row("chips_reset_title", "단축키 칩을 모두 초기화할까요?", "Reset all shortcut chips?", "要重置所有快捷键芯片吗？", "ショートカットチップをすべて初期化しますか？", "Сбросить все чипы-сочетания?", "รีเซ็ตชิปคีย์ลัดทั้งหมดไหม");
    row("chips_reset_body", "고정한 단축키 칩 {1}개를 모두 해제해요. 빠른 URL 칩은 그대로 남아요.", "All {1} pinned shortcut chips will be removed. Quick URL chips stay.", "将解除已固定的 {1} 个快捷键芯片。快捷 URL 芯片会保留。", "固定したショートカットチップ {1} 個をすべて外します。クイック URL チップは残ります。", "Будут сняты все закреплённые чипы-сочетания ({1}). Быстрые URL-чипы останутся.", "จะยกเลิกชิปคีย์ลัดที่ปักไว้ทั้งหมด {1} รายการ ชิป URL ด่วนยังคงอยู่");
    row("chips_reset_ok", "초기화", "Reset", "重置", "初期化", "Сбросить", "รีเซ็ต");
    row("chips_reset_done_toast", "단축키 칩을 모두 해제했어요", "All shortcut chips were removed", "已解除所有快捷键芯片", "ショートカットチップをすべて外しました", "Все чипы-сочетания сняты", "ยกเลิกชิปคีย์ลัดทั้งหมดแล้ว");
    row("wol_guide_title", "PC가 켜지지 않나요?", "PC not waking up?", "PC 没有开机？", "PC が起動しませんか？", "ПК не просыпается?", "PC ไม่ยอมเปิดไหม");
    row("wol_guide_sent", "매직 패킷을 보냈어요. 그래도 켜지지 않으면 ① 같은 Wi‑Fi(PC는 유선 랜 권장) ② BIOS/UEFI의 Wake-on-LAN 활성화 ③ Windows 빠른 시작 끄기 ④ 공유기에서 절전 후 매직 패킷 전달 설정을 확인하세요.", "Magic packet sent. If the PC still stays off, check: 1) same Wi‑Fi (wired Ethernet on the PC is best) 2) Wake-on-LAN enabled in BIOS/UEFI 3) Windows Fast Startup off 4) the router forwards magic packets after sleep.", "已发送魔术包。若仍未开机，请检查：① 同一 Wi‑Fi（PC 建议有线）② BIOS/UEFI 开启 Wake-on-LAN ③ 关闭 Windows 快速启动 ④ 路由器睡眠后转发魔术包的设置。", "マジックパケットを送信しました。起動しない場合は ① 同じ Wi‑Fi（PC は有線 LAN 推奨）② BIOS/UEFI の Wake-on-LAN 有効化 ③ Windows の高速スタートアップ無効 ④ ルーターのスリープ後のマジックパケット転送 設定を確認してください。", "Магический пакет отправлен. Если ПК не просыпается, проверьте: ① та же Wi‑Fi (на ПК лучше проводная сеть) ② Wake-on-LAN включён в BIOS/UEFI ③ «Быстрый запуск» Windows выключен ④ роутер передаёт магические пакеты после сна.", "ส่งแพ็กเก็ตเวทมนตร์แล้ว หากยังไม่เปิด ให้ตรวจ ① Wi‑Fi เดียวกัน (PC ควรใช้สาย LAN) ② เปิด Wake-on-LAN ใน BIOS/UEFI ③ ปิด Fast Startup ของ Windows ④ การตั้งค่าเราเตอร์ให้ส่งแพ็กเก็ตหลังหลับ");
    row("wol_guide_not_wifi", "같은 Wi‑Fi에 연결되어 있지 않아요. 휴대폰을 PC와 같은 Wi‑Fi에 연결한 뒤 다시 시도하세요 (UDP 브로드캐스트는 같은 네트워크 안에서만 전달돼요).", "You're not on Wi‑Fi right now. Connect the phone to the same Wi‑Fi as the PC and try again — UDP broadcasts only travel inside one network.", "当前未连接 Wi‑Fi。请将手机连到与 PC 相同的 Wi‑Fi 后重试——UDP 广播只会在同一网络内传输。", "Wi‑Fi に接続されていません。スマホを PC と同じ Wi‑Fi に接続して再試行してください（UDP ブロードキャストは同じネットワーク内だけに届きます）。", "Вы сейчас не в Wi‑Fi. Подключите телефон к той же Wi‑Fi, что и ПК, и повторите — UDP-броадкаст проходит только внутри одной сети.", "ตอนนี้ไม่ได้เชื่อมต่อ Wi‑Fi เชื่อมมือถือกับ Wi‑Fi เดียวกับ PC แล้วลองอีกครั้ง (UDP broadcast ไปได้เฉพาะในเครือข่ายเดียวกัน)");
    row("wol_guide_socket", "네트워크 소켓을 열지 못해 매직 패킷을 보내지 못했어요. Wi‑Fi(VPN·비행기 모드 아님)를 확인하고 다시 시도하세요.", "Could not open a network socket, so no magic packet was sent. Check Wi‑Fi (no VPN / airplane mode) and try again.", "无法打开网络套接字，未发送魔术包。请检查 Wi‑Fi（非 VPN / 飞行模式）后重试。", "ネットワークソケットを開けず、マジックパケットを送れませんでした。Wi‑Fi（VPN・機内モードでないこと）を確認して再試行してください。", "Не удалось открыть сетевой сокет, магический пакет не отправлен. Проверьте Wi‑Fi (без VPN и авиарежима) и повторите.", "เปิดซ็อกเก็ตเครือข่ายไม่ได้ จึงไม่ได้ส่งแพ็กเก็ต ตรวจ Wi‑Fi (ไม่ใช่ VPN/โหมดเครื่องบิน) แล้วลองอีกครั้ง");
    row("update_apk_corrupt", "받은 업데이트 파일이 손상되었거나 APK가 아니어서 설치를 중단했어요.", "The downloaded update is damaged or not an APK — installation stopped.", "下载的更新文件已损坏或不是 APK，已停止安装。", "ダウンロードした更新ファイルが破損しているか APK ではないため、インストールを中止しました。", "Загруженный файл обновления повреждён или не является APK — установка остановлена.", "ไฟล์อัปเดตที่ดาวน์โหลดมาเสียหายหรือไม่ใช่ APK จึงหยุดการติดตั้ง");
    // ---- v0.0.5 JSON backup (PC profiles, quick chips, trackpad settings; tokens opt-in) ----
    row("backup_sec", "백업 · 복원", "Backup & restore", "备份与恢复", "バックアップと復元", "Резервная копия и восстановление", "สำรองและกู้คืน");
    row("backup_caption", "PC 프로필 · URL 칩 · 단축키 칩 · 트랙패드 설정을 JSON 파일로 저장하고 불러와요.", "Save and restore PC profiles, URL chips, shortcut chips and trackpad settings in a JSON file.", "将 PC 配置、URL 芯片、快捷键芯片和触控板设置保存为 JSON 文件并恢复。", "PC プロフィール・URL チップ・ショートカットチップ・トラックパッド設定を JSON ファイルに保存して読み込みます。", "Сохраняйте и загружайте профили ПК, URL-чипы, чипы-сочетания и настройки трекпада в JSON-файле.", "บันทึกและโหลดโปรไฟล์ PC ชิป URL ชิปคีย์ลัด และการตั้งค่าแทร็กแพดเป็นไฟล์ JSON");
    row("backup_last_never", "아직 없음", "never", "尚未备份", "まだありません", "ещё не было", "ยังไม่มี");
    row("backup_last_line", "마지막 JSON 백업: {1} · 저장된 PC {2}대", "Last JSON backup: {1} · saved PCs: {2}", "上次 JSON 备份：{1} · 已保存 PC {2} 台", "最後の JSON バックアップ: {1} · 保存済み PC {2} 台", "Последняя JSON-копия: {1} · сохранено ПК: {2}", "สำรองข้อมูล JSON ล่าสุด: {1} · คอมพิวเตอร์ที่บันทึกไว้ {2} เครื่อง");
    row("backup_same_now", "지금과 같음", "same as now", "与现在相同", "現在と同じ", "совпадает с текущим", "ตรงกับตอนนี้");
    row("backup_changed_since", "이후 변경됨", "changed since", "之后有变更", "その後変更あり", "изменено после", "มีการเปลี่ยนแปลงภายหลัง");
    row("backup_tokens_title", "백업에 토큰 포함", "Include tokens in backup", "备份中包含令牌", "バックアップにトークンを含める", "Включить токены в копию", "รวมโทเค็นในไฟล์สำรอง");
    row("backup_tokens_sub", "끄면 PC 페어링 토큰을 파일에 쓰지 않아요 (기본값, 안전).", "When off, PC pairing tokens are not written to the file (default, safer).", "关闭时不会把 PC 配对令牌写入文件（默认，更安全）。", "オフにすると PC のペアリングトークンをファイルに書きません（既定・安全）。", "Выключено — токены сопряжения ПК не записываются в файл (по умолчанию, безопаснее).", "ปิดไว้จะไม่เขียนโทเค็นจับคู่ PC ลงในไฟล์ (ค่าเริ่มต้น ปลอดภัยกว่า)");
    row("backup_export_btn", "백업 내보내기", "Export backup", "导出备份", "バックアップを書き出す", "Экспорт копии", "ส่งออกไฟล์สำรอง");
    row("backup_import_btn", "백업 불러오기", "Import backup", "导入备份", "バックアップを読み込む", "Импорт копии", "นำเข้าไฟล์สำรอง");
    row("backup_exported_toast", "백업을 저장했어요: {1} — PC {2}개 · 칩 {3}개", "Backup saved: {1} — {2} PCs, {3} chips", "已保存备份：{1} — PC {2} 台、芯片 {3} 个", "バックアップを保存しました: {1} — PC {2} 台・チップ {3} 個", "Копия сохранена: {1} — ПК: {2}, чипов: {3}", "บันทึกไฟล์สำรองแล้ว: {1} — PC {2} เครื่อง · ชิป {3} รายการ");
    row("backup_imported_toast", "백업을 불러왔어요 — PC {1}개 · 칩 {2}개", "Backup restored — {1} PCs, {2} chips", "已恢复备份——PC {1} 台、芯片 {2} 个", "バックアップを読み込みました — PC {1} 台・チップ {2} 個", "Копия загружена — ПК: {1}, чипов: {2}", "นำเข้าไฟล์สำรองแล้ว — PC {1} เครื่อง ชิป {2} อัน");
    row("backup_invalid_toast", "백업 파일을 읽을 수 없어요. PadRemote 백업 JSON인지 확인하세요.", "Could not read the backup file. Check that it is a PadRemote backup JSON.", "无法读取备份文件。请确认是 PadRemote 备份 JSON。", "バックアップファイルを読み込めません。PadRemote のバックアップ JSON か確認してください。", "Не удалось прочитать файл копии. Убедитесь, что это JSON-копия PadRemote.", "อ่านไฟล์สำรองไม่ได้ ตรวจว่าเป็น JSON สำรองของ PadRemote");
    row("backup_read_failed_toast", "백업 파일을 열지 못했어요.", "Could not open the backup file.", "无法打开备份文件。", "バックアップファイルを開けませんでした。", "Не удалось открыть файл копии.", "เปิดไฟล์สำรองไม่ได้");
    row("backup_write_failed_toast", "백업을 저장하지 못했어요.", "Could not save the backup.", "无法保存备份。", "バックアップを保存できませんでした。", "Не удалось сохранить копию.", "บันทึกไฟล์สำรองไม่ได้");
    row("backup_no_file_picker_toast", "이 기기에서 파일 선택 화면을 열 수 없어요.", "No file picker is available on this device.", "此设备无法打开文件选择器。", "この端末ではファイル選択画面を開けません。", "На этом устройстве нет окна выбора файлов.", "อุปกรณ์นี้ไม่มีหน้าจอเลือกไฟล์");
    // ---- v0.0.6 backup restore result card + PC server compatibility notice ----
    row("backup_result_title", "백업 복원 결과", "Backup restore result", "备份还原结果", "バックアップ復元結果", "Результат восстановления копии", "ผลการกู้คืนไฟล์สำรอง");
    row("backup_result_error_title", "백업을 불러오지 못했어요", "Could not restore the backup", "无法还原备份", "バックアップを読み込めません", "Не удалось восстановить копию", "กู้คืนไฟล์สำรองไม่สำเร็จ");
    row("backup_result_profiles", "PC 프로필 — 추가 {1} · 갱신 {2} · 건너뜀 {3}", "PC profiles — added {1} · updated {2} · skipped {3}", "PC 配置 — 新增 {1} · 更新 {2} · 跳过 {3}", "PC プロフィール — 追加 {1} · 更新 {2} · スキップ {3}", "Профили ПК — добавлено {1} · обновлено {2} · пропущено {3}", "โปรไฟล์ PC — เพิ่ม {1} · อัปเดต {2} · ข้าม {3}");
    row("backup_result_urls", "URL 칩 — 추가 {1} · 갱신 {2} · 건너뜀 {3}", "URL chips — added {1} · updated {2} · skipped {3}", "URL 芯片 — 新增 {1} · 更新 {2} · 跳过 {3}", "URL チップ — 追加 {1} · 更新 {2} · スキップ {3}", "URL-чипы — добавлено {1} · обновлено {2} · пропущено {3}", "ชิป URL — เพิ่ม {1} · อัปเดต {2} · ข้าม {3}");
    row("backup_result_keys", "단축키 칩 — 추가 {1} · 갱신 {2} · 건너뜀 {3}", "Shortcut chips — added {1} · updated {2} · skipped {3}", "快捷键芯片 — 新增 {1} · 更新 {2} · 跳过 {3}", "ショートカットチップ — 追加 {1} · 更新 {2} · スキップ {3}", "Чипы-сочетания — добавлено {1} · обновлено {2} · пропущено {3}", "ชิปคีย์ลัด — เพิ่ม {1} · อัปเดต {2} · ข้าม {3}");
    row("backup_result_skipped", "건너뜀 사유 — 잘못된 항목 {1} · 중복 {2} · 상한 초과 {3}", "Skip reasons — invalid {1} · duplicate {2} · limit reached {3}", "跳过原因 — 无效项 {1} · 重复 {2} · 超出上限 {3}", "スキップ理由 — 不正な項目 {1} · 重複 {2} · 上限超過 {3}", "Причины пропуска — некорректные {1} · дубликаты {2} · достигнут предел {3}", "เหตุผลที่ข้าม — ไม่ถูกต้อง {1} · ซ้ำ {2} · เกินขีดจำกัด {3}");
    row("backup_result_settings", "트랙패드 설정 5개를 적용했어요.", "All 5 trackpad settings were applied.", "已应用 5 项触控板设置。", "トラックパッド設定 5 項目を適用しました。", "Применены все 5 настроек трекпада.", "ใช้การตั้งค่าแทร็กแพดทั้ง 5 รายการแล้ว");
    // ---- v0.1.7: restore difference summary (before this device / restored backup stamp) ----
    row("backup_delta_counts", "PC {1}대 · URL 칩 {2}개 · 단축키 칩 {3}개", "PCs {1} · URL chips {2} · shortcut chips {3}", "PC {1} 台 · URL 芯片 {2} 个 · 快捷键芯片 {3} 个", "PC {1} 台 · URL チップ {2} 個 · ショートカットチップ {3} 個", "ПК {1} · URL-чипов {2} · чипов-сочетаний {3}", "PC {1} เครื่อง · ชิป URL {2} อัน · ชิปคีย์ลัด {3} อัน");
    row("backup_delta_before", "복원 전 이 기기: {1}", "This device before restore: {1}", "还原前本机：{1}", "復元前のこの端末: {1}", "Это устройство до восстановления: {1}", "อุปกรณ์นี้ก่อนกู้คืน: {1}");
    row("backup_delta_changed", "달라진 점: {1}", "Changed: {1}", "变化：{1}", "変わった点: {1}", "Изменения: {1}", "สิ่งที่เปลี่ยน: {1}");
    row("backup_delta_none", "없음 — 복원 전 이 기기와 내용이 같습니다.", "none — identical to this device before the restore.", "无 — 与还原前的本机内容相同。", "なし — 復元前のこの端末と内容が同じです。", "нет — совпадает с этим устройством до восстановления.", "ไม่มี — เนื้อหาตรงกับอุปกรณ์นี้ก่อนกู้คืน");
    row("backup_delta_content", "개수는 같지만 내용이 달라졌습니다", "same counts, but the contents changed", "数量相同，但内容有变化", "件数は同じですが内容が変わりました", "количество то же, но содержимое изменилось", "จำนวนเท่าเดิมแต่เนื้อหาเปลี่ยนไป");
    row("backup_delta_pc", "PC {1} → {2}대 ({3})", "PCs {1} → {2} ({3})", "PC {1} → {2} 台（{3}）", "PC {1} → {2} 台 ({3})", "ПК {1} → {2} ({3})", "PC {1} → {2} เครื่อง ({3})");
    row("backup_delta_url", "URL 칩 {1} → {2}개 ({3})", "URL chips {1} → {2} ({3})", "URL 芯片 {1} → {2} 个（{3}）", "URL チップ {1} → {2} 個 ({3})", "URL-чипы {1} → {2} ({3})", "ชิป URL {1} → {2} อัน ({3})");
    row("backup_delta_key", "단축키 칩 {1} → {2}개 ({3})", "Shortcut chips {1} → {2} ({3})", "快捷键芯片 {1} → {2} 个（{3}）", "ショートカットチップ {1} → {2} 個 ({3})", "Чипы-сочетания {1} → {2} ({3})", "ชิปคีย์ลัด {1} → {2} อัน ({3})");
    row("backup_delta_restored", "이번에 복원한 백업: {1} · {2}", "Restored backup: {1} · {2}", "本次还原的备份：{1} · {2}", "今回復元したバックアップ: {1} · {2}", "Восстановленная копия: {1} · {2}", "ไฟล์สำรองที่กู้คืน: {1} · {2}");
    // ---- v0.1.0: app info card + backup export result counts ----
    row("app_info_overline", "APP", "APP", "应用", "アプリ", "ПРИЛОЖЕНИЕ", "แอป");
    row("app_info_title", "앱 정보", "App info", "应用信息", "アプリ情報", "О приложении", "ข้อมูลแอป");
    row("app_info_summary", "버전, 요청 권한, PC 서버 최소 호환, 저장된 PC 수를 한눈에 정리했어요.", "Version, requested permissions, minimum PC server and saved PCs at a glance.", "一览版本、请求的权限、最低 PC 服务器版本和已保存的 PC 数。", "バージョン・要求権限・PC サーバー最小対応・保存済み PC 数をまとめて確認できます。", "Версия, запрошенные разрешения, минимальная версия сервера ПК и число сохранённых ПК.", "สรุปเวอร์ชัน สิทธิ์ที่ขอ เซิร์ฟเวอร์ PC ขั้นต่ำ และจำนวน PC ที่บันทึกไว้");
    row("app_info_version_label", "버전", "Version", "版本", "バージョン", "Версия", "เวอร์ชัน");
    row("app_info_version_unknown", "확인할 수 없음", "Unknown", "无法确认", "確認できません", "Не удалось определить", "ไม่ทราบ");
    row("app_info_perms_label", "권한 ({1}개)", "Permissions ({1})", "权限（{1} 个）", "権限（{1} 個）", "Разрешения ({1})", "สิทธิ์ ({1} รายการ)");
    row("app_info_perms_pill", "{1}개만 요청", "{1} only", "仅 {1} 项", "{1} 個のみ", "Только {1}", "ขอเพียง {1} รายการ");
    row("app_info_perms_note", "저장소·알림 등 다른 권한은 요청하지 않아요. INTERNET은 PC 연결과 공식 GitHub Releases 업데이트 확인에만 써요.", "No storage, notification or other extra permissions are requested. INTERNET is used only for the PC connection and the official GitHub Releases update check.", "不请求存储、通知等其他权限。INTERNET 仅用于连接 PC 和检查官方 GitHub Releases 更新。", "ストレージや通知などの追加権限は要求しません。INTERNET は PC 接続と公式 GitHub Releases の更新確認にだけ使います。", "Других разрешений (хранилище, уведомления и т. п.) нет. INTERNET — только для подключения к ПК и проверки официальных GitHub Releases.", "ไม่ขอสิทธิ์อื่นเช่นที่จัดเก็บหรือการแจ้งเตือน ใช้ INTERNET เฉพาะการเชื่อมต่อ PC และการตรวจสอบอัปเดต GitHub Releases ทางการเท่านั้น");
    row("app_info_server_label", "PC 서버 최소 호환", "Minimum PC server", "最低 PC 服务器版本", "PC サーバー最小対応", "Минимальная версия сервера ПК", "เซิร์ฟเวอร์ PC ขั้นต่ำ");
    row("app_info_server_value", "v{1} 이상", "v{1}+", "v{1} 及以上", "v{1} 以上", "v{1} и выше", "v{1} ขึ้นไป");
    row("app_info_saved_badge", "저장 PC {1}/{2}대", "Saved PCs {1}/{2}", "已保存 PC {1}/{2}", "保存済み PC {1}/{2}", "ПК: {1}/{2}", "PC {1}/{2}");
    row("backup_result_export_title", "백업 내보내기 결과", "Backup export result", "备份导出结果", "バックアップ書き出し結果", "Результат экспорта копии", "ผลการส่งออกไฟล์สำรอง");
    row("backup_export_notice", "PC 프로필 {1}개 · 칩 {2}개를 저장했어요.", "Saved {1} PC profiles and {2} chips.", "已保存 PC 配置 {1} 个、芯片 {2} 个。", "PC プロフィール {1} 件・チップ {2} 件を保存しました。", "Сохранено профилей ПК: {1}, чипов: {2}.", "บันทึกโปรไฟล์ PC {1} รายการ · ชิป {2} รายการแล้ว");
    row("backup_lost_toast", "백업 데이터를 찾지 못했어요. 다시 내보내기를 눌러 주세요.", "The backup data was lost. Please tap Export again.", "找不到备份数据。请再次点击导出。", "バックアップデータが見つかりません。もう一度書き出しを押してください。", "Данные копии потеряны. Нажмите «Экспорт» ещё раз.", "ไม่พบข้อมูลสำรอง กรุณากดส่งออกอีกครั้ง");
    row("server_outdated_title", "PC 서버 업데이트 필요", "PC server update needed", "需要更新 PC 服务器", "PC サーバーの更新が必要", "Нужно обновить сервер ПК", "ต้องอัปเดตเซิร์ฟเวอร์ PC");
    row("server_outdated_body", "PC 서버가 v{1}이에요. 이 앱은 v{2} 이상 서버의 기능 플래그(GET /api/ping)를 사용해요. PC에서 새 padremote-pc-server.zip으로 서버를 업데이트하세요.", "The PC server is v{1}. This app uses the capability flags of server v{2} or newer (GET /api/ping). Update the PC server with the new padremote-pc-server.zip.", "PC 服务器为 v{1}。本应用使用 v{2} 或更新服务器的功能标志（GET /api/ping）。请在 PC 上用新的 padremote-pc-server.zip 更新服务器。", "PC サーバーは v{1} です。このアプリは v{2} 以降のサーバーの機能フラグ（GET /api/ping）を使います。PC で新しい padremote-pc-server.zip に更新してください。", "Сервер ПК — v{1}. Приложению нужны флаги возможностей сервера v{2} или новее (GET /api/ping). Обновите сервер новым padremote-pc-server.zip.", "เซิร์ฟเวอร์ PC เป็น v{1} แอปนี้ใช้แฟล็กความสามารถของเซิร์ฟเวอร์ v{2} ขึ้นไป (GET /api/ping) กรุณาอัปเดตเซิร์ฟเวอร์บน PC ด้วย padremote-pc-server.zip ใหม่");
    // ---- v0.0.8: connection diagnostics copy + saved-PC summary line ----
    row("conn_diag_btn", "연결 진단 복사", "Copy connection diagnostics", "复制连接诊断", "接続診断をコピー", "Копировать диагностику подключения", "คัดลอกการวินิจฉัยการเชื่อมต่อ");
    row("conn_diag_copied", "연결 진단을 복사했어요 (토큰 제외)", "Connection diagnostics copied (token excluded)", "已复制连接诊断（不含令牌）", "接続診断をコピーしました（トークンは含みません）", "Диагностика подключения скопирована (без токена)", "คัดลอกการวินิจฉัยการเชื่อมต่อแล้ว (ไม่รวมโทเคน)");
    row("diag_title", "PadRemote 연결 진단", "PadRemote connection diagnostics", "PadRemote 连接诊断", "PadRemote 接続診断", "Диагностика подключения PadRemote", "การวินิจฉัยการเชื่อมต่อ PadRemote");
    row("diag_app", "앱 버전: v{1}", "App version: v{1}", "应用版本：v{1}", "アプリ版: v{1}", "Версия приложения: v{1}", "เวอร์ชันแอป: v{1}");
    row("diag_pc", "PC: {1} ({2})", "PC: {1} ({2})", "PC：{1}（{2}）", "PC: {1} ({2})", "ПК: {1} ({2})", "PC: {1} ({2})");
    row("diag_pc_nolabel", "PC: {1}", "PC: {1}", "PC：{1}", "PC: {1}", "ПК: {1}", "PC: {1}");
    row("diag_not_configured", "설정: PC 주소나 토큰이 비어 있어요", "Setup: PC address or token is empty", "设置：PC 地址或令牌为空", "設定: PC アドレスまたはトークンが空です", "Настройка: адрес ПК или токен не заполнены", "การตั้งค่า: ที่อยู่ PC หรือโทเคนว่างอยู่");
    row("diag_state", "상태: {1}", "State: {1}", "状态：{1}", "状態: {1}", "Состояние: {1}", "สถานะ: {1}");
    row("diag_state_connected", "연결됨", "Connected", "已连接", "接続済み", "Подключено", "เชื่อมต่อแล้ว");
    row("diag_state_failed", "연결 실패 ({1})", "Connection failed ({1})", "连接失败（{1}）", "接続失敗 ({1})", "Ошибка подключения ({1})", "เชื่อมต่อไม่สำเร็จ ({1})");
    row("diag_state_unknown", "확인 안 됨", "Not checked yet", "尚未确认", "未確認", "Пока не проверено", "ยังไม่ได้ตรวจสอบ");
    row("diag_server", "PC 서버: v{1} · {2}", "PC server: v{1} · {2}", "PC 服务器：v{1} · {2}", "PC サーバー: v{1} · {2}", "Сервер ПК: v{1} · {2}", "เซิร์ฟเวอร์ PC: v{1} · {2}");
    row("diag_server_none", "PC 서버: 버전 확인 안 됨 (최소 v{1} 필요)", "PC server: version unknown (needs v{1}+)", "PC 服务器：版本未知（需要 v{1} 以上）", "PC サーバー: バージョン未確認（v{1} 以上が必要）", "Сервер ПК: версия неизвестна (нужна v{1}+)", "เซิร์ฟเวอร์ PC: ไม่ทราบเวอร์ชัน (ต้องใช้ v{1} ขึ้นไป)");
    row("diag_compat_ok", "호환 가능 (최소 v{1})", "Compatible (min v{1})", "兼容（最低 v{1}）", "互換（最低 v{1}）", "Совместимо (мин. v{1})", "เข้ากันได้ (ขั้นต่ำ v{1})");
    row("diag_compat_outdated", "구버전 (최소 v{1} 필요)", "Outdated (needs v{1}+)", "版本过旧（需要 v{1} 以上）", "旧バージョン（v{1} 以上が必要）", "Устарел (нужна v{1}+)", "เวอร์ชันเก่า (ต้องใช้ v{1} ขึ้นไป)");
    row("diag_compat_unknown", "호환 여부 확인 안 됨", "Compatibility unknown", "兼容性未知", "互換性未確認", "Совместимость неизвестна", "ไม่ทราบความเข้ากันได้");
    row("diag_rtt_both", "RTT: 상태 {1}ms · 핑 {2}ms", "RTT: status {1} ms · ping {2} ms", "RTT：状态 {1}ms · ping {2}ms", "RTT: 状態 {1}ms · ping {2}ms", "RTT: статус {1} мс · пинг {2} мс", "RTT: สถานะ {1}ms · ping {2}ms");
    row("diag_rtt_status", "RTT: 상태 {1}ms", "RTT: status {1} ms", "RTT：状态 {1}ms", "RTT: 状態 {1}ms", "RTT: статус {1} мс", "RTT: สถานะ {1}ms");
    row("diag_rtt_ping", "RTT: 핑 {1}ms", "RTT: ping {1} ms", "RTT：ping {1}ms", "RTT: ping {1}ms", "RTT: пинг {1} мс", "RTT: ping {1}ms");
    row("diag_rtt_none", "RTT: 확인 안 됨", "RTT: unknown", "RTT：未知", "RTT: 未確認", "RTT: неизвестно", "RTT: ไม่ทราบ");
    row("diag_last_ok", "마지막 성공: {1}", "Last success: {1}", "上次成功：{1}", "最後の成功: {1}", "Последний успех: {1}", "สำเร็จล่าสุด: {1}");
    row("diag_last_ok_never", "마지막 성공: 없음", "Last success: never", "上次成功：无", "最後の成功: なし", "Последний успех: нет", "สำเร็จล่าสุด: ไม่มี");
    row("diag_last_fail", "마지막 시도: {1} · 실패 ({2})", "Last attempt: {1} · failed ({2})", "上次尝试：{1} · 失败（{2}）", "最後の試行: {1} · 失敗 ({2})", "Последняя попытка: {1} · ошибка ({2})", "พยายามล่าสุด: {1} · ไม่สำเร็จ ({2})");
    row("diag_last_fail_none", "마지막 실패: 없음", "Last failure: none", "上次失败：无", "最後の失敗: なし", "Последняя ошибка: нет", "ล้มเหลวล่าสุด: ไม่มี");
    row("profile_summary_count", "저장됨 {1}개", "Saved: {1}", "已保存 {1} 个", "保存済み {1} 件", "Сохранено: {1}", "บันทึกไว้ {1} รายการ");
    row("profile_summary_recent", "저장됨 {1}개 · 최근 연결: {2} ({3})", "Saved: {1} · latest connection: {2} ({3})", "已保存 {1} 个 · 最近连接：{2}（{3}）", "保存済み {1} 件 · 最近の接続: {2} ({3})", "Сохранено: {1} · последнее подключение: {2} ({3})", "บันทึกไว้ {1} รายการ · เชื่อมต่อล่าสุด: {2} ({3})");
    row("profile_summary_none", "저장됨 {1}개 · 최근 연결 없음", "Saved: {1} · no connection yet", "已保存 {1} 个 · 暂无连接", "保存済み {1} 件 · 接続履歴なし", "Сохранено: {1} · подключений не было", "บันทึกไว้ {1} รายการ · ยังไม่เคยเชื่อมต่อ");

    // ---- v0.1.10: token masking, last connection, one-tap recovery, diagnostic report, backup validation, update retry ----
    row("token_show", "보기", "Show", "显示", "表示", "Показать", "แสดง");
    row("token_hide", "숨기기", "Hide", "隐藏", "非表示", "Скрыть", "ซ่อน");
    row("token_copy_btn", "토큰 복사", "Copy token", "复制令牌", "トークンをコピー", "Копировать токен", "คัดลอกโทเคน");
    row("token_copied_toast", "토큰을 복사했어요", "Token copied", "已复制令牌", "トークンをコピーしました", "Токен скопирован", "คัดลอกโทเคนแล้ว");
    row("token_masked_preview", "토큰 미리보기: {1}", "Token preview: {1}", "令牌预览：{1}", "トークン表示: {1}", "Предпросмотр токена: {1}", "ตัวอย่างโทเคน: {1}");
    row("token_masked_empty", "토큰 없음", "No token", "无令牌", "トークンなし", "Нет токена", "ไม่มีโทเคน");
    row("profile_token_line", "{1} — 토큰 {2}", "{1} — token {2}", "{1} — 令牌 {2}", "{1} — トークン {2}", "{1} — токен {2}", "{1} — โทเคน {2}");
    row("last_conn_none", "연결 기록 없음", "No connection history", "无连接记录", "接続履歴なし", "Подключений не было", "ไม่มีประวัติการเชื่อมต่อ");
    row("last_conn_today", "마지막 연결 · 오늘 {1}", "Last connection · today {1}", "最近连接 · 今天 {1}", "最後の接続 · 今日 {1}", "Последнее подключение · сегодня {1}", "เชื่อมต่อล่าสุด · วันนี้ {1}");
    row("last_conn_yesterday", "마지막 연결 · 어제 {1}", "Last connection · yesterday {1}", "最近连接 · 昨天 {1}", "最後の接続 · 昨日 {1}", "Последнее подключение · вчера {1}", "เชื่อมต่อล่าสุด · เมื่อวาน {1}");
    row("last_conn_date", "마지막 연결 · {1}", "Last connection · {1}", "最近连接 · {1}", "最後の接続 · {1}", "Последнее подключение · {1}", "เชื่อมต่อล่าสุด · {1}");
    row("recover_btn", "원터치 복구", "One-tap recovery", "一键恢复", "ワンタップ復旧", "Восстановление в один тап", "กู้คืนในแตะเดียว");
    row("recover_busy", "복구 확인 중…", "Checking recovery…", "正在检查恢复…", "復旧を確認中…", "Проверка восстановления…", "กำลังตรวจสอบการกู้คืน…");
    row("recover_step_token_title", "토큰 확인 필요", "Check the token", "需要检查令牌", "トークンを確認", "Проверьте токен", "ต้องตรวจสอบโทเคน");
    row("recover_step_token_body", "PC 서버 토큰이 바뀌었어요. PC 서버 화면의 새 토큰을 붙여넣고 원터치 복구를 다시 눌러 주세요.", "The PC server token changed. Paste the new token shown on the PC server screen, then tap One-tap recovery again.", "PC 服务器令牌已更改。请粘贴 PC 服务器画面上的新令牌，然后再次点按一键恢复。", "PC サーバーのトークンが変わりました。PC サーバー画面の新しいトークンを貼り付けて、ワンタップ復旧をもう一度押してください。", "Токен сервера ПК изменился. Вставьте новый токен с экрана сервера ПК и снова нажмите «Восстановление в один тап».", "โทเคนเซิร์ฟเวอร์ PC เปลี่ยนแล้ว วางโทเคนใหม่จากหน้าเซิร์ฟเวอร์ PC แล้วแตะกู้คืนในแตะเดียวอีกครั้ง");
    row("recover_step_wifi_title", "같은 Wi‑Fi · 방화벽 확인", "Same Wi‑Fi · firewall", "同一 Wi‑Fi · 防火墙", "同じ Wi‑Fi · ファイアウォール", "Тот же Wi‑Fi · брандмауэр", "Wi‑Fi เดียวกัน · ไฟร์วอลล์");
    row("recover_step_wifi_body", "PC가 켜져 있고 휴대폰과 같은 Wi‑Fi인지 확인하세요. Windows 방화벽에서 개인 네트워크의 서버 포트를 허용해야 해요.", "Check that the PC is on and on the same Wi‑Fi as the phone. Windows Firewall must allow the server port on the private network.", "请确认 PC 已开启并与手机连接同一 Wi‑Fi。Windows 防火墙必须允许专用网络上的服务器端口。", "PC が起動していてスマートフォンと同じ Wi‑Fi か確認してください。Windows ファイアウォールでプライベートネットワークのサーバーポートを許可する必要があります。", "Проверьте, что ПК включён и подключён к той же Wi‑Fi, что и телефон. Брандмауэр Windows должен разрешать порт сервера в частной сети.", "ตรวจว่า PC เปิดอยู่และใช้ Wi‑Fi เดียวกับโทรศัพท์ ไฟร์วอลล์ Windows ต้องอนุญาตพอร์ตเซิร์ฟเวอร์ในเครือข่ายส่วนตัว");
    row("recover_step_wol_title", "PC 깨우기(WOL)", "Wake the PC (WOL)", "唤醒 PC（WOL）", "PC を起こす (WOL)", "Разбудить ПК (WOL)", "ปลุก PC (WOL)");
    row("recover_step_wol_body", "PC가 꺼져 있을 수 있어요. 저장된 MAC으로 PC 깨우기를 보내고, 켜져 있다면 같은 Wi‑Fi·방화벽도 확인하세요.", "The PC may be off. Send Wake-on-LAN with the saved MAC; if it is on, also check same Wi‑Fi and the firewall.", "PC 可能已关机。用已保存的 MAC 发送网络唤醒；如果已开启，也请检查同一 Wi‑Fi 和防火墙。", "PC がオフの可能性があります。保存した MAC で Wake-on-LAN を送り、起動中なら同じ Wi‑Fi とファイアウォールも確認してください。", "ПК может быть выключен. Отправьте Wake-on-LAN на сохранённый MAC; если он включён, проверьте ту же Wi‑Fi и брандмауэр.", "PC อาจปิดอยู่ ส่ง Wake-on-LAN ด้วย MAC ที่บันทึกไว้ และถ้าเปิดอยู่ให้ตรวจ Wi‑Fi เดียวกันและไฟร์วอลล์ด้วย");
    row("recover_step_retry_title", "서버 응답 이상", "Server replied with an error", "服务器响应异常", "サーバー応答エラー", "Ошибка ответа сервера", "เซิร์ฟเวอร์ตอบกลับผิดพลาด");
    row("recover_step_retry_body", "PC 서버가 응답했지만 오류를 돌려줬어요. 잠시 후 원터치 복구를 다시 시도하세요.", "The PC server answered but returned an error. Try One-tap recovery again in a moment.", "PC 服务器有响应但返回了错误。请稍后再次尝试一键恢复。", "PC サーバーは応答しましたがエラーを返しました。少し後にもう一度ワンタップ復旧を試してください。", "Сервер ПК ответил, но вернул ошибку. Повторите восстановление через мгновение.", "เซิร์ฟเวอร์ PC ตอบกลับแต่มีข้อผิดพลาด ลองกู้คืนในแตะเดียวอีกครั้งในอีกสักครู่");
    row("recover_ok_toast", "다시 연결됐어요", "Reconnected", "已重新连接", "再接続しました", "Подключение восстановлено", "เชื่อมต่ออีกครั้งแล้ว");
    row("recover_still_fail_toast", "아직 연결되지 않았어요 — 안내를 확인하세요", "Still not connected — check the guidance", "仍未连接 — 请查看提示", "まだ接続できません — 案内を確認してください", "Всё ещё нет подключения — проверьте подсказку", "ยังเชื่อมต่อไม่ได้ — โปรดดูคำแนะนำ");
    row("recover_wol_btn", "PC 깨우기(WOL)", "Wake PC (WOL)", "唤醒 PC（WOL）", "PC を起こす (WOL)", "Разбудить ПК (WOL)", "ปลุก PC (WOL)");
    row("recover_wol_sent", "PC 깨우기 신호를 보냈어요. 10초 뒤 원터치 복구를 다시 눌러 보세요.", "Wake-on-LAN sent. Tap One-tap recovery again in 10 seconds.", "已发送唤醒信号。10 秒后请再次点按一键恢复。", "起動信号を送りました。10 秒後にワンタップ復旧をもう一度押してください。", "Сигнал Wake-on-LAN отправлен. Через 10 секунд снова нажмите восстановление.", "ส่งสัญญาณปลุก PC แล้ว อีก 10 วินาทีให้แตะกู้คืนในแตะเดียวอีกครั้ง");
    row("recover_wol_missing", "MAC 주소를 입력해야 PC 깨우기를 보낼 수 있어요.", "Enter a MAC address to send Wake-on-LAN.", "输入 MAC 地址后才能发送网络唤醒。", "MAC アドレスを入力すると Wake-on-LAN を送れます。", "Введите MAC-адрес, чтобы отправить Wake-on-LAN.", "ต้องกรอกที่อยู่ MAC ก่อนจึงจะส่ง Wake-on-LAN ได้");
    // ---- v0.1.14 connection quality one-liner + failure hints ----
    row("quality_good", "양호", "Good", "良好", "良好", "Хорошо", "ดี");
    row("quality_fair", "보통", "Fair", "一般", "普通", "Средне", "ปานกลาง");
    row("quality_slow", "느림", "Slow", "慢", "遅い", "Медленно", "ช้า");
    row("quality_unknown", "측정 안 됨", "Not measured", "未测量", "未計測", "Не измерено", "ยังไม่ได้วัด");
    row("quality_measuring", "측정 중…", "Measuring…", "测量中…", "計測中…", "Измерение…", "กำลังวัด…");
    row("quality_line", "{1}ms · {2}", "{1} ms · {2}", "{1}ms · {2}", "{1}ms · {2}", "{1} мс · {2}", "{1}ms · {2}");
    row("quality_typical", "평소 {1}ms", "typical {1} ms", "平时 {1}ms", "普段 {1}ms", "обычно {1} мс", "ปกติ {1}ms");
    row("quality_spike", "평소보다 느림", "slower than usual", "比平时慢", "普段より遅い", "медленнее обычного", "ช้ากว่าปกติ");
    row("quality_hint_token", "토큰이 올바르지 않음 — 새 토큰 입력", "Token is wrong — enter the new token", "令牌不正确 — 请输入新令牌", "トークンが正しくありません — 新しいトークンを入力", "Неверный токен — введите новый токен", "โทเคนไม่ถูกต้อง — ใส่โทเคนใหม่");
    row("quality_hint_timeout", "응답 없음 — PC 절전·방화벽·같은 Wi‑Fi 확인", "No reply — check PC sleep, firewall, same Wi‑Fi", "无响应 — 请检查 PC 睡眠、防火墙、同一 Wi‑Fi", "応答なし — PC のスリープ・ファイアウォール・同じ Wi‑Fi を確認", "Нет ответа — проверьте сон ПК, брандмауэр, ту же Wi‑Fi", "ไม่ตอบกลับ — ตรวจการพักเครื่อง PC ไฟร์วอลล์ และ Wi‑Fi เดียวกัน");
    row("quality_hint_refused", "연결 거부 — PC 서버 실행·방화벽 확인", "Connection refused — check the PC server and firewall", "连接被拒绝 — 请检查 PC 服务器和防火墙", "接続拒否 — PC サーバーの実行とファイアウォールを確認", "Подключение отклонено — проверьте запуск сервера ПК и брандмауэр", "การเชื่อมต่อถูกปฏิเสธ — ตรวจเซิร์ฟเวอร์ PC และไฟร์วอลล์");
    row("quality_hint_host", "PC 주소를 찾을 수 없음 — IP·같은 Wi‑Fi 확인", "PC address not found — check the IP and same Wi‑Fi", "找不到 PC 地址 — 请检查 IP 和同一 Wi‑Fi", "PC アドレスが見つかりません — IP と同じ Wi‑Fi を確認", "Адрес ПК не найден — проверьте IP и ту же Wi‑Fi", "ไม่พบที่อยู่ PC — ตรวจ IP และ Wi‑Fi เดียวกัน");
    row("quality_hint_network", "연결할 수 없음 — 같은 Wi‑Fi·PC 절전·방화벽 확인", "Cannot connect — check same Wi‑Fi, PC sleep, firewall", "无法连接 — 请检查同一 Wi‑Fi、PC 睡眠、防火墙", "接続できません — 同じ Wi‑Fi・PC のスリープ・ファイアウォールを確認", "Нет подключения — проверьте ту же Wi‑Fi, сон ПК, брандмауэр", "เชื่อมต่อไม่ได้ — ตรวจ Wi‑Fi เดียวกัน การพักเครื่อง PC และไฟร์วอลล์");
    row("quality_hint_http", "PC 서버 오류 — 잠시 후 재시도", "PC server error — retry in a moment", "PC 服务器错误 — 请稍后重试", "PC サーバーのエラー — 少し後で再試行", "Ошибка сервера ПК — повторите через мгновение", "เซิร์ฟเวอร์ PC ผิดพลาด — ลองใหม่ในอีกสักครู่");
    row("quality_retry_btn", "빠른 재연결", "Quick reconnect", "快速重连", "クイック再接続", "Быстрое переподключение", "เชื่อมต่อใหม่อย่างรวดเร็ว");
    // v0.1.15: recent-sample spread (min~max), latency jitter and sample count.
    row("quality_typical_range", "평소 {1}ms ({2}~{3}ms · 흔들림 {4}ms · 표본 {5}개)", "typical {1} ms ({2}–{3} ms · jitter {4} ms · {5} samples)", "平时 {1}ms ({2}~{3}ms · 抖动 {4}ms · {5}个样本)", "普段 {1}ms ({2}~{3}ms · 揺らぎ {4}ms · 標本{5}個)", "обычно {1} мс ({2}–{3} мс · джиттер {4} мс · {5} проб)", "ปกติ {1}ms ({2}~{3}ms · แกว่ง {4}ms · {5} ตัวอย่าง)");
    row("quality_spike_range", "평소보다 느림 (평소 {1}ms · {2}~{3}ms · 흔들림 {4}ms · 표본 {5}개)", "slower than usual (typical {1} ms · {2}–{3} ms · jitter {4} ms · {5} samples)", "比平时慢 (平时 {1}ms · {2}~{3}ms · 抖动 {4}ms · {5}个样本)", "普段より遅い (普段 {1}ms · {2}~{3}ms · 揺らぎ {4}ms · 標本{5}個)", "медленнее обычного (обычно {1} мс · {2}–{3} мс · джиттер {4} мс · {5} проб)", "ช้ากว่าปกติ (ปกติ {1}ms · {2}~{3}ms · แกว่ง {4}ms · {5} ตัวอย่าง)");
    row("diag_export_btn", "진단 로그 내보내기", "Export diagnostic log", "导出诊断日志", "診断ログを書き出す", "Экспорт журнала диагностики", "ส่งออกบันทึกการวินิจฉัย");
    row("diag_export_copied", "진단 로그를 복사했어요 (토큰·MAC·IP 마스킹)", "Diagnostic log copied (token, MAC and IP masked)", "已复制诊断日志（令牌、MAC、IP 已遮蔽）", "診断ログをコピーしました（トークン・MAC・IP はマスク）", "Журнал диагностики скопирован (токен, MAC и IP скрыты)", "คัดลอกบันทึกการวินิจฉัยแล้ว (มาสก์โทเคน MAC และ IP)");
    row("report_title", "PadRemote 진단 보고서 (민감 정보 마스킹)", "PadRemote diagnostic report (sensitive data masked)", "PadRemote 诊断报告（敏感信息已遮蔽）", "PadRemote 診断レポート（機密情報はマスク）", "Отчёт диагностики PadRemote (чувствительные данные скрыты)", "รายงานการวินิจฉัย PadRemote (มาสก์ข้อมูลอ่อนไหว)");
    row("report_app", "앱 버전: v{1} ({2})", "App version: v{1} ({2})", "应用版本：v{1}（{2}）", "アプリ版: v{1} ({2})", "Версия приложения: v{1} ({2})", "เวอร์ชันแอป: v{1} ({2})");
    row("report_platform_android", "Android", "Android", "Android", "Android", "Android", "Android");
    row("report_platform_pwa", "PWA", "PWA", "PWA", "PWA", "PWA", "PWA");
    row("report_pc", "PC: {1} ({2})", "PC: {1} ({2})", "PC：{1}（{2}）", "PC: {1} ({2})", "ПК: {1} ({2})", "PC: {1} ({2})");
    row("report_pc_nolabel", "PC: {1}", "PC: {1}", "PC：{1}", "PC: {1}", "ПК: {1}", "PC: {1}");
    row("report_state", "상태: {1}", "State: {1}", "状态：{1}", "状態: {1}", "Состояние: {1}", "สถานะ: {1}");
    row("report_server", "PC 서버: v{1} · {2}", "PC server: v{1} · {2}", "PC 服务器：v{1} · {2}", "PC サーバー: v{1} · {2}", "Сервер ПК: v{1} · {2}", "เซิร์ฟเวอร์ PC: v{1} · {2}");
    row("report_server_none", "PC 서버: 확인 안 됨", "PC server: unknown", "PC 服务器：未知", "PC サーバー: 未確認", "Сервер ПК: неизвестно", "เซิร์ฟเวอร์ PC: ไม่ทราบ");
    row("report_last_error", "마지막 오류 코드: {1}", "Last error code: {1}", "最后错误代码：{1}", "最後のエラーコード: {1}", "Последний код ошибки: {1}", "รหัสข้อผิดพลาดล่าสุด: {1}");
    row("report_last_error_none", "마지막 오류 코드: 없음", "Last error code: none", "最后错误代码：无", "最後のエラーコード: なし", "Последний код ошибки: нет", "รหัสข้อผิดพลาดล่าสุด: ไม่มี");
    row("report_net", "네트워크: {1}", "Network: {1}", "网络：{1}", "ネットワーク: {1}", "Сеть: {1}", "เครือข่าย: {1}");
    row("report_net_wifi", "Wi‑Fi", "Wi‑Fi", "Wi‑Fi", "Wi‑Fi", "Wi‑Fi", "Wi‑Fi");
    row("report_net_mobile", "모바일 데이터", "Mobile data", "移动数据", "モバイルデータ", "Мобильные данные", "ข้อมูลมือถือ");
    row("report_net_none", "연결 없음", "No connection", "无连接", "接続なし", "Нет подключения", "ไม่มีการเชื่อมต่อ");
    row("report_net_unknown", "확인 안 됨", "Unknown", "未知", "未確認", "Неизвестно", "ไม่ทราบ");
    row("report_counts", "저장된 PC {1}대 · 칩 {2}개", "Saved PCs {1} · chips {2}", "已保存 PC {1} 台 · 芯片 {2} 个", "保存済み PC {1} 台 · チップ {2} 個", "Сохранено ПК: {1} · чипов: {2}", "PC ที่บันทึก {1} เครื่อง · ชิป {2} รายการ");
    row("report_masked_mac", "PC MAC: {1}", "PC MAC: {1}", "PC MAC：{1}", "PC MAC: {1}", "MAC ПК: {1}", "MAC ของ PC: {1}");
    row("report_masked_mac_none", "PC MAC: 없음", "PC MAC: none", "PC MAC：无", "PC MAC: なし", "MAC ПК: нет", "MAC ของ PC: ไม่มี");
    row("report_redacted_note", "※ 토큰·인증 헤더·페어링 URL 비밀값은 제외했고, MAC과 IP 끝자리는 가렸어요.", "Note: tokens, auth headers and pairing URL secrets are excluded; MAC and the last IP octets are masked.", "注：令牌、认证头和配对 URL 的机密值已排除，MAC 和 IP 末段已遮蔽。", "※ トークン・認証ヘッダー・ペアリング URL の秘密値は除外し、MAC と IP の末尾は隠しています。", "※ Токены, заголовки авторизации и секреты URL привязки исключены; MAC и последние октеты IP скрыты.", "※ ไม่รวมโทเคน เฮดเดอร์ยืนยันตัวตน และความลับใน URL จับคู่ และมาสก์ MAC กับส่วนท้ายของ IP แล้ว");
    row("backup_field_document", "문서 전체", "whole document", "整个文档", "文書全体", "весь документ", "เอกสารทั้งหมด");
    row("backup_reject_title", "백업 파일을 적용하지 않았어요", "Backup not applied", "未应用备份", "バックアップを適用しませんでした", "Копия не применена", "ยังไม่ได้นำไฟล์สำรองไปใช้");
    row("backup_reject_body", "문제 항목: {1}\n이유: {2}", "Invalid field: {1}\nReason: {2}", "有问题的项目：{1}\n原因：{2}", "問題の項目: {1}\n理由: {2}", "Проблемное поле: {1}\nПричина: {2}", "รายการที่มีปัญหา: {1}\nเหตุผล: {2}");
    row("backup_reject_toast", "백업 파일을 적용하지 않았어요: {1}", "Backup not applied: {1}", "未应用备份：{1}", "バックアップを適用しませんでした: {1}", "Копия не применена: {1}", "ยังไม่ได้นำไฟล์สำรองไปใช้: {1}");
    row("backup_err_too_large", "파일이 너무 커요 (최대 256 KB)", "File is too large (max 256 KB)", "文件过大（最大 256 KB）", "ファイルが大きすぎます（最大 256 KB）", "Файл слишком большой (макс. 256 КБ)", "ไฟล์มีขนาดใหญ่เกินไป (สูงสุด 256 KB)");
    row("backup_err_too_deep", "JSON 중첩이 너무 깊어요 (최대 16단계)", "JSON nesting is too deep (max 16 levels)", "JSON 嵌套过深（最多 16 层）", "JSON の入れ子が深すぎます（最大 16 段）", "Слишком глубокая вложенность JSON (макс. 16 уровней)", "JSON ซ้อนกันลึกเกินไป (สูงสุด 16 ระดับ)");
    row("backup_err_empty", "파일이 비어 있어요", "File is empty", "文件为空", "ファイルが空です", "Файл пуст", "ไฟล์ว่างเปล่า");
    row("backup_err_invalid_json", "JSON 형식이 올바르지 않아요", "Malformed JSON", "JSON 格式不正确", "JSON の形式が正しくありません", "Некорректный JSON", "รูปแบบ JSON ไม่ถูกต้อง");
    row("backup_err_not_object", "JSON 최상위가 객체가 아니에요", "Top-level JSON is not an object", "JSON 顶层不是对象", "JSON の最上位がオブジェクトではありません", "Верхний уровень JSON — не объект", "JSON ระดับบนสุดไม่ใช่ออบเจ็กต์");
    row("backup_err_wrong_app", "PadRemote 백업이 아니에요 (app 값이 PadRemote가 아님)", "Not a PadRemote backup (app is not PadRemote)", "不是 PadRemote 备份（app 值不是 PadRemote）", "PadRemote のバックアップではありません（app が PadRemote ではない）", "Это не копия PadRemote (app не PadRemote)", "ไม่ใช่ไฟล์สำรองของ PadRemote (ค่า app ไม่ใช่ PadRemote)");
    row("backup_err_bad_version", "version이 1이 아니에요", "version is not 1", "version 不是 1", "version が 1 ではありません", "version не равен 1", "ค่า version ไม่ใช่ 1");
    row("backup_err_version_newer", "이 앱보다 새 버전({1})의 백업이라 열 수 없어요", "Backup is for a newer version ({1}) than this app", "备份来自更新版本（{1}），无法打开", "このアプリより新しいバージョン（{1}）のバックアップなので開けません", "Копия создана более новой версией ({1}), открыть нельзя", "ไฟล์สำรองมาจากเวอร์ชันที่ใหม่กว่า ({1}) จึงเปิดไม่ได้");
    row("backup_err_bad_schema", "schema 값이 PadRemote.backup.v1이 아니에요", "schema is not PadRemote.backup.v1", "schema 值不是 PadRemote.backup.v1", "schema が PadRemote.backup.v1 ではありません", "schema не равен PadRemote.backup.v1", "ค่า schema ไม่ใช่ PadRemote.backup.v1");
    row("backup_err_invalid_type", "형식(타입)이 올바르지 않아요: {1}", "Wrong value type: {1}", "类型不正确：{1}", "型が正しくありません: {1}", "Неверный тип значения: {1}", "ชนิดข้อมูลไม่ถูกต้อง: {1}");
    row("backup_err_out_of_range", "값이 허용 범위를 벗어났어요: {1}", "Value is out of range: {1}", "值超出允许范围：{1}", "値が許容範囲外です: {1}", "Значение вне допустимого диапазона: {1}", "ค่าอยู่นอกช่วงที่อนุญาต: {1}");
    row("update_retry_btn", "다시 시도", "Try again", "重试", "再試行", "Повторить", "ลองอีกครั้ง");
    row("update_download_progress", "다운로드 중 {1}", "Downloading {1}", "正在下载 {1}", "ダウンロード中 {1}", "Загрузка {1}", "กำลังดาวน์โหลด {1}");
    row("update_download_failed_retry", "다운로드에 실패했어요. 기존에 받아 둔 APK는 그대로예요.", "Download failed. The previously downloaded APK is kept.", "下载失败。之前下载的 APK 仍然保留。", "ダウンロードに失敗しました。以前の APK はそのまま残っています。", "Ошибка загрузки. Ранее загруженный APK сохранён.", "ดาวน์โหลดไม่สำเร็จ APK ที่ดาวน์โหลดไว้เดิมยังอยู่ครบ");
    // ---- v0.1.30: download retry progress + cancel, 16 s timeout budget label, diagnostics summary ----
    row("update_download_retry", "다시 시도 {1}/{2} — 다시 내려받는 중…", "Retry {1}/{2} — downloading again…", "第 {1}/{2} 次重试 — 正在重新下载…", "再試行 {1}/{2} — 再ダウンロード中…", "Попытка {1}/{2} — загрузка заново…", "ลองใหม่ {1}/{2} — กำลังดาวน์โหลดใหม่…");
    row("update_download_cancel_btn", "다운로드 취소", "Cancel download", "取消下载", "ダウンロードをキャンセル", "Отмена", "ยกเลิก");
    row("update_download_canceling", "다운로드를 취소하는 중…", "Canceling the download…", "正在取消下载…", "ダウンロードをキャンセル中…", "Отмена загрузки…", "กำลังยกเลิกการดาวน์โหลด…");
    row("update_download_canceled", "업데이트 다운로드를 취소했어요.", "Update download canceled.", "已取消更新下载。", "アップデートのダウンロードをキャンセルしました。", "Загрузка обновления отменена.", "ยกเลิกการดาวน์โหลดอัปเดตแล้ว");
    row("update_canceled_title", "다운로드 취소", "Download canceled", "已取消下载", "ダウンロードをキャンセル", "Загрузка отменена", "ยกเลิกการดาวน์โหลด");
    row("update_reason_timeout_budget", "시간 초과 ({1}초 예산)", "Timed out ({1} s budget)", "超时（{1} 秒预算）", "タイムアウト（{1}秒予算）", "Тайм-аут (бюджет {1} с)", "หมดเวลา (งบ {1} วินาที)");
    row("update_diag_summary", "확인 요약", "Check summary", "检查摘要", "確認の要約", "Сводка проверок", "สรุปการตรวจสอบ");
    // ---- v0.1.30: unified diagnostics share template (PadCTS v1.3.12 · PayCal v0.5.7 parity) ----
    row("update_diag_subject", "PadRemote v{1} 진단", "PadRemote v{1} diagnostics", "PadRemote v{1} 诊断", "PadRemote v{1} 診断", "PadRemote v{1} — диагностика", "PadRemote v{1} การวินิจฉัย");
    row("update_diag_header", "PadRemote v{1} 업데이트 진단", "PadRemote v{1} update diagnostics", "PadRemote v{1} 更新诊断", "PadRemote v{1} アップデート診断", "PadRemote v{1} — диагностика обновлений", "PadRemote v{1} ข้อมูลวินิจฉัยการอัปเดต");
    row("update_filter_state", "필터 선택: {1}", "Selected filter: {1}", "已选筛选：{1}", "選択フィルター: {1}", "Выбранный фильтр: {1}", "ตัวกรองที่เลือก: {1}");
    row("share_no_app_copied", "공유 앱이 없어 복사했습니다", "No app to share with, copied instead", "没有可分享的应用，已复制", "共有できるアプリが無いためコピーしました", "Приложение для отправки не найдено — скопировано", "ไม่มีแอปให้แชร์ จึงคัดลอกแล้ว");
    row("share_unavailable_failed", "공유 앱이 없고 진단 정보도 복사하지 못했습니다", "No app to share with, and the diagnostics could not be copied", "没有可分享的应用，也未能复制诊断信息", "共有できるアプリが無く、診断情報もコピーできませんでした", "Приложение для отправки не найдено, и диагностику скопировать не удалось", "ไม่มีแอปให้แชร์ และคัดลอกข้อมูลวินิจฉัยไม่สำเร็จ");
    // ---- v0.1.31: collapsible history, failure-detail dialog, cancel state (PadGuard v0.3.5 · NextStop v0.1.39 · PadCTS v1.3.11 alignment) ----
    row("update_history_more", "자세히 보기", "Show all", "查看全部", "すべて表示", "Показать все", "แสดงทั้งหมด");
    row("update_history_less", "접기", "Collapse", "收起", "たたむ", "Свернуть", "ยุบ");
    row("update_history_toggle_a11y", "확인 기록 {1}건 {2}", "Check history, {1} record(s): {2}", "检查记录 {1} 条：{2}", "確認履歴 {1} 件 {2}", "История проверок, {1} записей: {2}", "ประวัติการตรวจ {1} รายการ: {2}");
    row("update_detail_title_fail", "확인 실패 상세 · {1}", "Check failed · {1}", "检查失败详情 · {1}", "確認失敗の詳細 · {1}", "Ошибка проверки · {1}", "รายละเอียดการตรวจล้มเหลว · {1}");
    row("update_detail_title_plain", "확인 실패 상세", "Check failure details", "检查失败详情", "確認失敗の詳細", "Подробности ошибки проверки", "รายละเอียดการตรวจล้มเหลว");
    row("update_detail_time", "시각", "Time", "时间", "時刻", "Время", "เวลา");
    row("update_detail_result", "결과", "Result", "结果", "結果", "Результат", "ผลลัพธ์");
    row("update_detail_reason", "오류 사유", "Error reason", "错误原因", "エラー理由", "Причина ошибки", "สาเหตุข้อผิดพลาด");
    row("update_detail_class", "분류", "Category", "分类", "分類", "Категория", "ประเภท");
    row("update_detail_no_reason", "기록된 사유가 없습니다", "No reason recorded", "没有记录原因", "記録された理由がありません", "Причина не записана", "ไม่มีสาเหตุที่บันทึกไว้");
    row("update_detail_unknown_time", "알 수 없음", "Unknown", "未知", "不明", "Неизвестно", "ไม่ทราบ");
    row("update_detail_open_a11y", "탭하여 오류 사유를 자세히 봅니다", "Tap to see the full error reason", "点按查看完整错误原因", "タップしてエラー理由の詳細を表示", "Нажмите, чтобы посмотреть причину ошибки", "แตะเพื่อดูสาเหตุข้อผิดพลาดทั้งหมด");
    row("update_detail_open_a11y_next", "탭하여 오류 사유와 다음 행동을 자세히 봅니다", "Tap to see the full error reason and next step", "点按查看完整错误原因和下一步", "タップしてエラー理由と次の行動の詳細を表示", "Нажмите, чтобы посмотреть причину ошибки и что делать дальше", "แตะเพื่อดูสาเหตุข้อผิดพลาดและสิ่งที่ควรทำต่อ");
    row("update_detail_close", "닫기", "Close", "关闭", "閉じる", "Закрыть", "ปิด");
    row("update_detail_copy_btn", "복사", "Copy", "复制", "コピー", "Копировать", "คัดลอก");
    row("update_detail_copied_toast", "실패 상세를 복사했어요", "Failure details copied", "已复制失败详情", "失敗の詳細をコピーしました", "Подробности ошибки скопированы", "คัดลอกรายละเอียดที่ล้มเหลวแล้ว");
    row("update_download_canceling_short", "취소하는 중…", "Canceling…", "正在取消…", "キャンセル中…", "Отмена…", "กำลังยกเลิก…");
    row("update_download_cancel_a11y", "업데이트 다운로드 취소", "Cancel the update download", "取消更新下载", "アップデートのダウンロードをキャンセル", "Отменить загрузку обновления", "ยกเลิกการดาวน์โหลดอัปเดต");
    row("update_download_cancel_a11y_canceling", "업데이트 다운로드 취소하는 중", "Canceling the update download", "正在取消更新下载", "アップデートのダウンロードをキャンセル中", "Отмена загрузки обновления", "กำลังยกเลิกการดาวน์โหลดอัปเดต");
    row("update_download_canceled_ms", "업데이트 다운로드를 취소했어요 ({1} ms)", "Update download canceled ({1} ms)", "已取消更新下载（{1} ms）", "アップデートのダウンロードをキャンセルしました（{1} ms）", "Загрузка обновления отменена ({1} мс)", "ยกเลิกการดาวน์โหลดอัปเดตแล้ว ({1} ms)");
    row("update_download_cancel_too_late", "다운로드가 이미 끝나 취소하지 못했어요 — 받아 둔 업데이트는 [설치 화면 열기]에서 설치할 수 있어요", "The download had already finished, so it could not be canceled — install the downloaded update from [Open install screen]", "下载已经结束，无法取消 — 已下载的更新可在 [打开安装界面] 中安装", "ダウンロードはすでに終わったためキャンセルできませんでした — 受け取った更新は [インストール画面を開く] からインストールできます", "Загрузка уже завершилась, поэтому отменить её не удалось — установите скачанное обновление через [Открыть экран установки]", "การดาวน์โหลดเสร็จสิ้นแล้ว จึงยกเลิกไม่ได้ — ติดตั้งอัปเดตที่ดาวน์โหลดไว้ได้จาก [เปิดหน้าจอติดตั้ง]");
    row("update_diag_cancel", "다운로드 취소", "Download cancel", "取消下载", "ダウンロードのキャンセル", "Отмена загрузки", "การยกเลิกดาวน์โหลด");
    // ---- v0.1.39: download history 3 records + elapsed ms + retry prefix + progress bar (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 parity) ----
    row("update_download_retry_prefix", "다시 시도 {1}/{2} · {3}", "Retry {1}/{2} · {3}", "第 {1}/{2} 次重试 · {3}", "再試行 {1}/{2} · {3}", "Попытка {1}/{2} · {3}", "ลองใหม่ {1}/{2} · {3}");
    row("update_last_dl_ok", "성공 · {1} · {2}", "OK · {1} · {2}", "成功 · {1} · {2}", "成功 · {1} · {2}", "Успешно · {1} · {2}", "สำเร็จ · {1} · {2}");
    row("update_last_dl_canceled", "취소 · {1}", "Canceled · {1}", "已取消 · {1}", "キャンセル · {1}", "Отменено · {1}", "ยกเลิก · {1}");
    row("update_last_dl_space", "실패 · {1} · 저장 공간 부족", "Failed · {1} · not enough storage", "失败 · {1} · 存储空间不足", "失敗 · {1} · 保存容量不足", "Ошибка · {1} · недостаточно места", "ล้มเหลว · {1} · พื้นที่จัดเก็บไม่พอ");
    row("update_last_dl_failed", "실패 · {1} · {2}", "Failed · {1} · {2}", "失败 · {1} · {2}", "失敗 · {1} · {2}", "Ошибка · {1} · {2}", "ล้มเหลว · {1} · {2}");
    row("update_dl_history_title", "다운로드 기록 (최근 {1}건)", "Download history (last {1})", "下载记录（最近 {1} 条）", "ダウンロード履歴（直近 {1} 件）", "История загрузок (последние {1})", "ประวัติการดาวน์โหลด (ล่าสุด {1} รายการ)");
    row("update_dl_history_clear_a11y", "다운로드 기록 {1}건 비우기", "Clear {1} download record(s)", "清空 {1} 条下载记录", "ダウンロード履歴 {1} 件を消去", "Очистить историю загрузок ({1})", "ล้างประวัติการดาวน์โหลด {1} รายการ");
    row("update_dl_history_clear_title", "다운로드 기록을 비울까요?", "Clear the download history?", "要清空下载记录吗？", "ダウンロード履歴を消去しますか？", "Очистить историю загрузок?", "ล้างประวัติการดาวน์โหลดใช่ไหม?");
    row("update_dl_history_clear_body", "최근 다운로드 기록 {1}건을 지웁니다. 받아 둔 업데이트는 그대로 남습니다.", "Removes the last {1} download record(s). A downloaded update stays.", "将删除最近 {1} 条下载记录。已下载的更新会保留。", "直近のダウンロード履歴 {1} 件を削除します。ダウンロード済みの更新は残ります。", "Удаляет последние записи загрузок ({1}). Загруженное обновление остаётся.", "ลบประวัติการดาวน์โหลดล่าสุด {1} รายการ อัปเดตที่ดาวน์โหลดไว้ยังคงอยู่");
    row("update_dl_history_cleared_toast", "다운로드 기록을 비웠어요", "Download history cleared", "已清空下载记录", "ダウンロード履歴を消去しました", "История загрузок очищена", "ล้างประวัติการดาวน์โหลดแล้ว");
    // ---- v0.1.39: failed/canceled download row detail dialog + SHA prefix line + [다시 다운로드] (PadCTS v1.3.15 · PadFont v1.3.13 · SmoothOS v0.5.5 parity) ----
    row("update_hist_canceled", "취소", "Canceled", "已取消", "キャンセル", "Отменено", "ยกเลิก");
    row("update_dl_detail_title_plain", "다운로드 실패 상세", "Download failed · details", "下载失败详情", "ダウンロード失敗の詳細", "Подробности ошибки загрузки", "รายละเอียดการดาวน์โหลดล้มเหลว");
    row("update_dl_detail_title_fail", "다운로드 실패 상세 · {1}", "Download failed · {1}", "下载失败详情 · {1}", "ダウンロード失敗の詳細 · {1}", "Ошибка загрузки · {1}", "รายละเอียดการดาวน์โหลดล้มเหลว · {1}");
    row("update_dl_detail_title_canceled", "다운로드 취소 상세", "Download canceled · details", "已取消下载详情", "ダウンロードキャンセルの詳細", "Подробности отмены загрузки", "รายละเอียดการยกเลิกดาวน์โหลด");
    row("update_dl_reason_space", "저장 공간 부족", "Not enough storage", "存储空间不足", "保存容量不足", "Недостаточно места", "พื้นที่จัดเก็บไม่พอ");
    row("update_dl_reason_sha", "SHA-256 불일치", "SHA-256 mismatch", "SHA-256 不匹配", "SHA-256 不一致", "Несовпадение SHA-256", "SHA-256 ไม่ตรงกัน");
    row("update_dl_reason_integrity", "파일 무결성 확인 실패", "File integrity check failed", "文件完整性检查失败", "ファイル整合性チェック失敗", "Ошибка проверки целостности файла", "ตรวจสอบความสมบูรณ์ของไฟล์ไม่ผ่าน");
    row("update_dl_detail_sha", "SHA 기대 {1} · 실제 {2}", "SHA expected {1} · actual {2}", "SHA 期望 {1} · 实际 {2}", "SHA 期待 {1} · 実際 {2}", "SHA ожидался {1} · получен {2}", "SHA คาดหวัง {1} · ได้จริง {2}");
    row("update_dl_retry_btn", "다시 다운로드", "Download again", "重新下载", "再ダウンロード", "Скачать снова", "ดาวน์โหลดใหม่");
    row("update_dl_cancel_reason", "사용자가 다운로드를 취소했어요", "The user canceled the download", "用户已取消下载", "ユーザーがダウンロードをキャンセルしました", "Пользователь отменил загрузку", "ผู้ใช้ยกเลิกการดาวน์โหลด");
    row("update_dl_next_offline", "인터넷 연결을 확인한 뒤 [다시 다운로드]를 눌러 주세요.", "Check your internet connection, then tap [Download again].", "请检查网络连接后点按 [重新下载]。", "インターネット接続を確認してから [再ダウンロード] を押してください。", "Проверьте подключение к интернету и нажмите [Скачать снова].", "ตรวจสอบการเชื่อมต่ออินเทอร์เน็ตแล้วแตะ [ดาวน์โหลดอีกครั้ง]");
    row("update_dl_next_timeout", "네트워크가 느려요. 연결을 확인한 뒤 [다시 다운로드]를 눌러 주세요.", "The network is slow. Check the connection, then tap [Download again].", "网络较慢。请检查连接后点按 [重新下载]。", "ネットワークが遅いようです。接続を確認してから [再ダウンロード] を押してください。", "Сеть работает медленно. Проверьте подключение и нажмите [Скачать снова].", "เครือข่ายช้า ลองตรวจสอบการเชื่อมต่อแล้วแตะ [ดาวน์โหลดอีกครั้ง]");
    row("update_dl_next_http", "GitHub 서버가 잠시 바쁠 수 있어요. 잠시 후 [다시 다운로드]를 눌러 주세요.", "GitHub may be busy for a moment. Try [Download again] shortly.", "GitHub 服务器可能暂时繁忙。请稍后点按 [重新下载]。", "GitHub サーバーが一時的に混み合っている可能性があります。しばらくしてから [再ダウンロード] を押してください。", "Сервер GitHub может быть временно занят. Попробуйте [Скачать снова] чуть позже.", "เซิร์ฟเวอร์ GitHub อาจไม่ว่างชั่วคราว ลองแตะ [ดาวน์โหลดอีกครั้ง] ในอีกสักครู่");
    row("update_dl_next_verify", "받은 파일을 확인하지 못했어요. [다시 다운로드]로 다시 받아 주세요.", "The downloaded file could not be verified. Tap [Download again] to get it again.", "无法验证下载的文件。请点按 [重新下载] 再次获取。", "ダウンロードしたファイルを確認できませんでした。[再ダウンロード] でもう一度取得してください。", "Не удалось проверить загруженный файл. Нажмите [Скачать снова], чтобы получить его заново.", "ตรวจสอบไฟล์ที่ดาวน์โหลดไม่สำเร็จ แตะ [ดาวน์โหลดอีกครั้ง] เพื่อดาวน์โหลดใหม่");
    row("update_dl_next_failed", "잠시 후 [다시 다운로드]를 눌러 주세요.", "Try [Download again] in a moment.", "请稍后点按 [重新下载]。", "しばらくしてから [再ダウンロード] を押してください。", "Попробуйте [Скачать снова] чуть позже.", "ลองแตะ [ดาวน์โหลดอีกครั้ง] ในอีกสักครู่");
    row("update_dl_next_space", "저장 공간을 비운 뒤 [다시 다운로드]를 눌러 주세요.", "Free up some storage, then tap [Download again].", "请释放存储空间后点按 [重新下载]。", "保存容量を空けてから [再ダウンロード] を押してください。", "Освободите место и нажмите [Скачать снова].", "ล้างพื้นที่จัดเก็บแล้วแตะ [ดาวน์โหลดอีกครั้ง]");
    row("update_dl_next_canceled", "다시 받으려면 [다시 다운로드]를 눌러 주세요.", "Tap [Download again] to get it again.", "如需重新下载，请点按 [重新下载]。", "もう一度受け取るには [再ダウンロード] を押してください。", "Чтобы скачать снова, нажмите [Скачать снова].", "ต้องการดาวน์โหลดใหม่ แตะ [ดาวน์โหลดอีกครั้ง]");
    // ---- v0.1.39: download stats line · long-press copy · digest-disagree label (PadCTS v1.3.16 · SmoothOS v0.5.6 · PadGuard v0.3.8) ----
    row("update_dl_stats", "최근 {1}건 중 성공 {2}건 ({3}%) · 평균 {4} ms", "Last {1} downloads: {2} succeeded ({3}%) · avg {4} ms", "最近 {1} 次中成功 {2} 次（{3}%）· 平均 {4} ms", "直近 {1} 件中 成功 {2} 件（{3}%）· 平均 {4} ms", "Последние {1}: успешно {2} ({3}%) · среднее {4} мс", "ล่าสุด {1} ครั้ง: สำเร็จ {2} ({3}%) · เฉลี่ย {4} ms");
    row("update_dl_stats_rate", "최근 {1}건 중 성공 {2}건 ({3}%)", "Last {1} downloads: {2} succeeded ({3}%)", "最近 {1} 次中成功 {2} 次（{3}%）", "直近 {1} 件中 成功 {2} 件（{3}%）", "Последние {1}: успешно {2} ({3}%)", "ล่าสุด {1} ครั้ง: สำเร็จ {2} ({3}%)");
    row("update_dl_longpress_a11y", "길게 눌러 상세를 복사합니다", "Long-press to copy the details", "长按复制详情", "長押しで詳細をコピーします", "Долгое нажатие копирует подробности", "กดค้างเพื่อคัดลอกรายละเอียด");
    row("update_dl_copy_empty", "복사할 내용이 없어요.", "Nothing to copy.", "没有可复制的内容。", "コピーする内容がありません。", "Нечего копировать.", "ไม่มีเนื้อหาให้คัดลอก");
    row("update_dl_detail_copied_toast", "다운로드 실패 상세를 복사했어요.", "Download failure details copied.", "已复制下载失败详情。", "ダウンロード失敗の詳細をコピーしました。", "Подробности ошибки загрузки скопированы.", "คัดลอกรายละเอียดการดาวน์โหลดที่ล้มเหลวแล้ว");
    row("update_dl_reason_digest", "API 다이제스트 불일치", "API digest mismatch", "API 摘要不匹配", "API ダイジェスト不一致", "Несовпадение хеша API", "ไดเจสต์ API ไม่ตรงกัน");
    row("update_dl_detail_sha_api", "API 다이제스트 {1} · 체크섬 {2}", "API digest {1} · checksum {2}", "API 摘要 {1} · 校验文件 {2}", "API ダイジェスト {1} · チェックサム {2}", "Хеш API {1} · контрольная сумма {2}", "ไดเจสต์ API {1} · เช็กซัม {2}");
    row("update_diag_dl_stats", "다운로드 통계", "Download stats", "下载统计", "ダウンロード統計", "Статистика загрузок", "สถิติการดาวน์โหลด");
    // ---- v0.1.39: pending APK summary/[파일 지우기], success detail, sha-asset damage, download filter/collapse/share (PayCal v0.6.2 · PadCTS v1.3.17 · PadFont v1.3.15 · SmoothOS v0.5.7 parity) ----
    row("update_dl_pending_file", "받아 둔 업데이트 파일", "Waiting update file", "已下载的更新文件", "待機中の更新ファイル", "Ожидающий файл обновления", "ไฟล์อัปเดตที่รอติดตั้ง");
    row("update_dl_delete_btn", "파일 지우기", "Delete file", "删除文件", "ファイルを削除", "Удалить файл", "ลบไฟล์");
    row("update_dl_delete_a11y", "받아 둔 업데이트 파일 {1} 지우기", "Delete the waiting update file {1}", "删除已下载的更新文件 {1}", "待機中の更新ファイル {1} を削除", "Удалить ожидающий файл обновления {1}", "ลบไฟล์อัปเดตที่รอติดตั้ง {1}");
    row("update_dl_delete_busy_toast", "다운로드 중에는 받아 둔 파일을 지울 수 없습니다", "The waiting file cannot be deleted while a download is running", "下载过程中无法删除已下载的文件", "ダウンロード中は待機中のファイルを削除できません", "Во время загрузки ожидающий файл удалить нельзя", "ไม่สามารถลบไฟล์ที่รอติดตั้งระหว่างดาวน์โหลดได้");
    row("update_dl_deleted_toast", "받아 둔 업데이트 파일을 지웠습니다", "Waiting update file deleted", "已删除已下载的更新文件", "待機中の更新ファイルを削除しました", "Ожидающий файл обновления удалён", "ลบไฟล์อัปเดตที่รอติดตั้งแล้ว");
    row("update_dl_delete_failed_toast", "받아 둔 업데이트 파일을 지우지 못했습니다", "Could not delete the waiting update file", "无法删除已下载的更新文件", "待機中の更新ファイルを削除できませんでした", "Не удалось удалить ожидающий файл обновления", "ลบไฟล์อัปเดตที่รอติดตั้งไม่สำเร็จ");
    row("update_dl_detail_title_ok", "다운로드 성공 상세", "Download succeeded · details", "下载成功详情", "ダウンロード成功の詳細", "Подробности успешной загрузки", "รายละเอียดการดาวน์โหลดสำเร็จ");
    row("update_dl_detail_file_label", "파일", "File", "文件", "ファイル", "Файл", "ไฟล์");
    row("update_dl_detail_ok_body", "SHA-256 검증까지 끝난 업데이트 파일이에요.", "This update file passed its SHA-256 check.", "该更新文件已通过 SHA-256 校验。", "SHA-256 検証まで完了した更新ファイルです。", "Файл обновления прошёл проверку SHA-256.", "ไฟล์อัปเดตนี้ผ่านการตรวจสอบ SHA-256 แล้ว");
    row("update_dl_open_pending_a11y", "탭하여 받아 둔 업데이트 파일을 자세히 봅니다", "Tap to see the waiting update file details", "点按查看已下载的更新文件详情", "タップして待機中の更新ファイルの詳細を表示", "Нажмите, чтобы посмотреть ожидающий файл обновления", "แตะเพื่อดูรายละเอียดไฟล์อัปเดตที่รอติดตั้ง");
    row("update_dl_reason_sha_asset", "체크섬 파일 손상", "Checksum file damaged", "校验文件损坏", "チェックサムファイル破損", "Файл контрольной суммы повреждён", "ไฟล์เช็กซัมเสียหาย");
    row("update_dl_detail_sha_asset", "체크섬 파일 손상 · 원인: {1}", "Checksum file damaged · cause: {1}", "校验文件损坏 · 原因：{1}", "チェックサムファイル破損 · 原因: {1}", "Файл контрольной суммы повреждён · причина: {1}", "ไฟล์เช็กซัมเสียหาย · สาเหตุ: {1}");
    row("update_dl_next_sha_asset", "게시된 체크섬 파일이 손상되었습니다. 잠시 뒤 [다시 다운로드]를 눌러 주세요.", "The published checksum file is damaged. Try [Download again] in a moment.", "发布的校验文件已损坏。请稍后点按 [重新下载]。", "公開されたチェックサムファイルが壊れています。しばらくしてから [再ダウンロード] を押してください。", "Опубликованный файл контрольной суммы повреждён. Чуть позже нажмите [Скачать снова].", "ไฟล์เช็กซัมที่เผยแพร่เสียหาย ลองแตะ [ดาวน์โหลดอีกครั้ง] ในอีกสักครู่");
    row("update_dl_sha_asset_len65", "65자 해시", "65-char hex", "65 位十六进制", "65桁の16進", "65-значный хеш", "แฮช 65 ตัว");
    row("update_dl_sha_asset_two", "서로 다른 해시 2개", "two digests", "两个不同摘要", "異なるハッシュ2つ", "Два разных хеша", "แฮชต่างกัน 2 ค่า");
    row("update_dl_sha_asset_name", "파일명 속 해시", "digest in file name", "文件名中的摘要", "ファイル名のハッシュ", "Хеш в имени файла", "แฮชในชื่อไฟล์");
    row("update_dl_sha_asset_format", "형식 오류", "bad format", "格式错误", "形式エラー", "Ошибка формата", "รูปแบบผิด");
    row("update_dl_sha_asset_empty", "빈 파일", "empty file", "空文件", "空ファイル", "Пустой файл", "ไฟล์ว่าง");
    row("update_dl_filter_empty_ok", "성공한 다운로드 기록이 없어요.", "No successful downloads.", "没有成功的下载记录。", "成功したダウンロードはありません。", "Успешных загрузок нет.", "ไม่มีการดาวน์โหลดที่สำเร็จ");
    row("update_dl_filter_empty_fail", "실패한 다운로드 기록이 없어요.", "No failed downloads.", "没有失败的下载记录。", "失敗したダウンロードはありません。", "Неудачных загрузок нет.", "ไม่มีการดาวน์โหลดที่ล้มเหลว");
    row("update_dl_toggle_a11y", "다운로드 기록 {1}건 {2}", "Download history, {1} record(s): {2}", "下载记录 {1} 条：{2}", "ダウンロード履歴 {1} 件 {2}", "История загрузок, {1} записей: {2}", "ประวัติการดาวน์โหลด {1} รายการ {2}");
    row("update_dl_share_summary", "최근 받기 요약: {1}", "Recent downloads: {1}", "最近下载摘要：{1}", "直近のダウンロード概要: {1}", "Сводка загрузок: {1}", "สรุปการดาวน์โหลดล่าสุด: {1}");
    row("update_download_eta", "남은 시간 약 {1}초", "about {1} s left", "剩余约 {1} 秒", "残り約 {1} 秒", "осталось около {1} с", "อีกประมาณ {1} วินาที");
    row("update_dl_counts", "성공 {1} · 취소 {2} · 실패 {3}", "OK {1} · canceled {2} · failed {3}", "成功 {1} · 取消 {2} · 失败 {3}", "成功 {1} · キャンセル {2} · 失敗 {3}", "успешно {1} · отменено {2} · ошибок {3}", "สำเร็จ {1} · ยกเลิก {2} · ล้มเหลว {3}");
    row("update_dl_delete_title", "받아 둔 업데이트 파일을 지울까요?", "Delete the downloaded update file?", "要删除已下载的更新文件吗？", "アップデートファイルを削除しますか？", "Удалить загруженный файл обновления?", "ลบไฟล์อัปเดตที่โหลดไว้ไหม");
    row("update_dl_delete_body", "{1}\n\n지우면 [업데이트 설치]가 사라지고 다시 내려받아야 합니다.", "{1}\n\nOnce deleted, [Install update] disappears and you will need to download it again.", "{1}\n\n删除后 [安装更新] 会消失，需要重新下载。", "{1}\n\n削除すると [アップデートをインストール] が消え、もう一度ダウンロードが必要です。", "{1}\n\nПосле удаления [Установить обновление] исчезнет, и обновление придётся скачать заново.", "{1}\n\nเมื่อลบแล้ว [ติดตั้งอัปเดต] จะหายไปและต้องดาวน์โหลดใหม่อีกครั้ง");
    row("update_dl_delete_confirm", "지우기", "Delete", "删除", "削除", "Удалить", "ลบ");
    row("update_dl_signer_line", "대기 APK 서명 키 · {1} · {2}", "Pending APK signing key · {1} · {2}", "待安装 APK 签名密钥 · {1} · {2}", "待機中 APK の署名キー · {1} · {2}", "Ключ подписи ожидающего APK · {1} · {2}", "คีย์ลงนาม APK ที่รอติดตั้ง · {1} · {2}");
    row("update_signer_match", "일치", "matches", "一致", "一致", "совпадает", "ตรงกัน");
    row("update_signer_mismatch", "불일치", "mismatch", "不一致", "不一致", "не совпадает", "ไม่ตรงกัน");
    row("update_signer_unknown", "확인 불가", "unknown", "无法确认", "確認不可", "неизвестно", "ตรวจสอบไม่ได้");
    row("update_records_summary", "확인 {1}건(성공률 {2}%) · 다운로드 {3}건(성공률 {4}%)", "Checks {1} (pass {2}%) · Downloads {3} (ok {4}%)", "检查 {1} 条(成功率 {2}%) · 下载 {3} 条(成功率 {4}%)", "確認 {1} 件(成功率 {2}%) · ダウンロード {3} 件(成功率 {4}%)", "Проверки {1} (успех {2}%) · Загрузки {3} (успех {4}%)", "ตรวจ {1} (สำเร็จ {2}%) · ดาวน์โหลด {3} (สำเร็จ {4}%)");
    row("update_records_more", "기록 펼치기", "Show records", "展开记录", "記録を表示", "Показать записи", "แสดงประวัติ");
    row("update_records_less", "기록 접기", "Collapse records", "收起记录", "記録を折りたたむ", "Свернуть записи", "ยุบประวัติ");
    row("update_records_toggle_a11y", "기록 요약, 확인 {1}건 · 다운로드 {2}건, {3}", "Records summary, {1} checks · {2} downloads, {3}", "记录摘要，检查 {1} 条 · 下载 {2} 条，{3}", "記録の概要、確認 {1} 件 · ダウンロード {2} 件、{3}", "Сводка записей: проверок {1} · загрузок {2}, {3}", "สรุปประวัติ ตรวจ {1} รายการ · ดาวน์โหลด {2} รายการ {3}");
    row("update_summary_btn", "기록 요약", "Records summary", "记录摘要", "記録の概要", "Сводка записей", "สรุปประวัติ");
    row("update_summary_btn_a11y", "확인·다운로드 기록 요약을 보고 복사하거나 공유", "See the check and download records summary, copy or share it", "查看检查与下载记录摘要，可复制或分享", "確認・ダウンロード記録の概要を見て、コピーや共有をする", "Посмотреть сводку проверок и загрузок, скопировать или отправить", "ดูสรุปประวัติการตรวจและดาวน์โหลด คัดลอกหรือแชร์");
    row("update_summary_title", "기록 요약", "Records summary", "记录摘要", "記録の概要", "Сводка записей", "สรุปประวัติ");
    row("update_summary_none", "없음", "None", "无", "なし", "Нет", "ไม่มี");
    row("update_summary_check_head", "확인 기록 · {1}", "Check records · {1}", "检查记录 · {1}", "確認記録 · {1}", "История проверок · {1}", "ประวัติการตรวจ · {1}");
    row("update_summary_dl_head", "다운로드 기록 · {1}", "Download records · {1}", "下载记录 · {1}", "ダウンロード履歴 · {1}", "История загрузок · {1}", "ประวัติการดาวน์โหลด · {1}");
    row("update_summary_counts", "건수 · {1}", "Counts · {1}", "数量 · {1}", "件数 · {1}", "Счёт · {1}", "จำนวน · {1}");
    row("update_summary_newest_check_fail", "최신 확인 실패 · {1}", "Latest check failure · {1}", "最新检查失败 · {1}", "最新の確認失敗 · {1}", "Последняя ошибка проверки · {1}", "การตรวจล้มเหลวล่าสุด · {1}");
    row("update_summary_newest_dl_fail", "최신 다운로드 실패 · {1}", "Latest download failure · {1}", "最新下载失败 · {1}", "最新のダウンロード失敗 · {1}", "Последняя ошибка загрузки · {1}", "การดาวน์โหลดล้มเหลวล่าสุด · {1}");
    row("update_summary_check_stats", "최근 {1}건 중 성공 {2}건 ({3}%) · 평균 {4} ms", "Recent {1} checks: {2} succeeded ({3}%) · avg {4} ms", "最近 {1} 次中成功 {2} 次（{3}%）· 平均 {4} ms", "直近 {1} 件中 成功 {2} 件（{3}%）· 平均 {4} ms", "Последние {1} проверок: успешно {2} ({3}%) · среднее {4} мс", "ล่าสุด {1} ครั้ง: สำเร็จ {2} ({3}%) · เฉลี่ย {4} ms");
    row("update_summary_copied_toast", "기록 요약을 복사했어요.", "Records summary copied.", "已复制记录摘要。", "記録の概要をコピーしました。", "Сводка записей скопирована.", "คัดลอกสรุปประวัติแล้ว");
    row("update_summary_share_subject", "PadRemote {1} 기록 요약", "PadRemote {1} records summary", "PadRemote {1} 记录摘要", "PadRemote {1} 記録の概要", "PadRemote {1} — сводка записей", "PadRemote {1} สรุปประวัติ");
    row("update_summary_share_chooser", "기록 요약 공유", "Share records summary", "分享记录摘要", "記録の概要を共有", "Поделиться сводкой записей", "แชร์สรุปประวัติ");
    // ---- v0.1.39: failure-class download filters · trend line · summary clear shortcuts (PadCTS v1.3.20 · PadFont v1.3.17 · PayCal v0.6.4 parity) ----
    row("update_dl_class_http_403", "HTTP 403", "HTTP 403", "HTTP 403", "HTTP 403", "HTTP 403", "HTTP 403");
    row("update_dl_class_timeout", "시간 초과", "Timeout", "超时", "タイムアウト", "Тайм-аут", "หมดเวลา");
    row("update_dl_class_checksum", "체크섬 불일치", "Checksum mismatch", "校验和不匹配", "チェックサム不一致", "Несовпадение суммы", "ค่าเช็กซัมไม่ตรงกัน");
    row("update_dl_class_sha_asset", "체크섬 파일 손상", "Checksum file damaged", "校验文件损坏", "チェックサムファイル破損", "Файл суммы повреждён", "ไฟล์เช็กซัมเสียหาย");
    row("update_dl_class_space", "저장 공간 부족", "Not enough storage", "存储空间不足", "保存容量不足", "Недостаточно места", "พื้นที่จัดเก็บไม่พอ");
    row("update_dl_class_http_5xx", "HTTP 5xx", "HTTP 5xx", "HTTP 5xx", "HTTP 5xx", "HTTP 5xx", "HTTP 5xx");
    row("update_dl_class_other", "그 밖의 실패", "Other failure", "其他失败", "その他の失敗", "Другая ошибка", "ความล้มเหลวอื่นๆ");
    row("update_dl_no_failures", "실패 없음", "No failures", "没有失败", "失敗なし", "Ошибок нет", "ไม่มีความล้มเหลว");
    row("update_diag_dl_classes", "다운로드 실패 분류: {1}", "Download failures: {1}", "下载失败分类：{1}", "ダウンロード失敗の分類: {1}", "Ошибки загрузки: {1}", "การจำแนกความล้มเหลวของการดาวน์โหลด: {1}");
    row("update_dl_filter_empty", "{1} 기록이 없어요.", "No {1} records.", "没有{1}记录。", "{1}の記録はありません。", "Записей «{1}» нет.", "ไม่มีประวัติ {1}");
    row("update_dl_history_filtered", "다운로드 기록 · {1} {2}건 / 전체 {3}건", "Download history · {1} {2} of {3}", "下载记录 · {1} {2} 条 / 全部 {3} 条", "ダウンロード履歴 · {1} {2}件 / 全体 {3}件", "История загрузок · {1}: {2} из {3}", "ประวัติการดาวน์โหลด · {1} {2} รายการ / ทั้งหมด {3} รายการ");
    row("update_trend_up", "상승", "Up", "上升", "上昇", "рост", "ขึ้น");
    row("update_trend_down", "하락", "Down", "下降", "下降", "спад", "ลง");
    row("update_trend_same", "유지", "Same", "持平", "維持", "ровно", "คงที่");
    row("update_dl_trend", "성공률 추세 · 이전 {1}건 {2}% → 최신 1건 {3}% ({4})", "Success trend · previous {1}: {2}% → latest: {3}% ({4})", "成功率趋势 · 之前 {1} 次 {2}% → 最新 1 次 {3}%（{4}）", "成功率の推移 · 以前 {1} 件 {2}% → 最新 1 件 {3}%（{4}）", "Тренд успеха · ранее {1}: {2}% → последняя: {3}% ({4})", "แนวโน้มความสำเร็จ · ก่อน {1} ครั้ง {2}% → ล่าสุด {3}% ({4})");
    row("update_check_trend", "확인 성공률 추세 · 이전 {1}건 {2}% → 최신 1건 {3}% ({4})", "Check trend · previous {1}: {2}% → latest: {3}% ({4})", "检查成功率趋势 · 之前 {1} 次 {2}% → 最新 1 次 {3}%（{4}）", "確認成功率の推移 · 以前 {1} 件 {2}% → 最新 1 件 {3}%（{4}）", "Тренд проверок · ранее {1}: {2}% → последняя: {3}% ({4})", "แนวโน้มการตรวจ · ก่อน {1} ครั้ง {2}% → ล่าสุด {3}% ({4})");
    // ---- v0.1.39: check failure-class filters · HTTP 5xx/TLS next actions · one-time clear undo (SmoothOS v0.6.1 · PayCal v0.6.6 parity) ----
    row("update_class_offline", "오프라인", "Offline", "离线", "オフライン", "Офлайн", "ออฟไลน์");
    row("update_hist_filtered", "확인 기록 · {1} {2}건 / 전체 {3}건", "Check history · {1} {2} of {3}", "检查记录 · {1} {2} 条 / 全部 {3} 条", "確認履歴 · {1} {2}件 / 全体 {3}件", "История проверок · {1}: {2} из {3}", "ประวัติการตรวจ · {1} {2} รายการ / ทั้งหมด {3} รายการ");
    row("update_diag_check_classes", "확인 실패 분류: {1}", "Check failures: {1}", "检查失败分类：{1}", "確認失敗の分類: {1}", "Ошибки проверок: {1}", "การจำแนกความล้มเหลวของการตรวจ: {1}");
    row("update_summary_check_classes", "확인 실패 분류 · {1}", "Check failure classes · {1}", "检查失败分类 · {1}", "確認失敗の分類 · {1}", "Классы ошибок проверок · {1}", "ประเภทความล้มเหลวของการตรวจ · {1}");
    row("update_next_5xx", "서버가 잠시 응답하지 않았어요(HTTP 5xx). 잠시 뒤 [업데이트 확인]을 다시 눌러 주세요.", "The server did not respond for a moment (HTTP 5xx). Tap [Check for updates] again shortly.", "服务器暂时没有响应（HTTP 5xx）。请稍后再点按 [检查更新]。", "サーバーが一時的に応答しませんでした（HTTP 5xx）。しばらくしてから [アップデートを確認] をもう一度押してください。", "Сервер временно не ответил (HTTP 5xx). Снова нажмите [Проверить обновления] чуть позже.", "เซิร์ฟเวอร์ไม่ตอบสนองชั่วคราว (HTTP 5xx) ลองแตะ [ตรวจสอบอัปเดต] อีกครั้งในอีกสักครู่");
    row("update_next_tls", "보안 연결(TLS)을 확인하지 못했어요. Wi-Fi나 모바일 네트워크를 바꿔 다시 확인해 주세요.", "Could not verify the secure connection (TLS). Switch Wi-Fi or mobile network and check again.", "无法验证安全连接（TLS）。请切换 Wi-Fi 或移动网络后重试。", "セキュア接続（TLS）を確認できませんでした。Wi-Fi かモバイルネットワークを切り替えて再確認してください。", "Не удалось проверить защищённое соединение (TLS). Переключитесь на другую сеть Wi-Fi или мобильную сеть и повторите.", "ตรวจสอบการเชื่อมต่อที่ปลอดภัย (TLS) ไม่ได้ ลองสลับ Wi‑Fi หรือเครือข่ายมือถือแล้วตรวจสอบอีกครั้ง");
    row("update_dl_next_5xx", "서버가 잠시 응답하지 않았어요(HTTP 5xx). 잠시 뒤 [다시 다운로드]를 눌러 주세요.", "The server did not respond for a moment (HTTP 5xx). Tap [Download again] shortly.", "服务器暂时没有响应（HTTP 5xx）。请稍后点按 [重新下载]。", "サーバーが一時的に応答しませんでした（HTTP 5xx）。しばらくしてから [再ダウンロード] を押してください。", "Сервер временно не ответил (HTTP 5xx). Нажмите [Скачать снова] чуть позже.", "เซิร์ฟเวอร์ไม่ตอบสนองชั่วคราว (HTTP 5xx) ลองแตะ [ดาวน์โหลดอีกครั้ง] ในอีกสักครู่");
    row("update_dl_next_tls", "보안 연결(TLS)을 확인하지 못했어요. Wi-Fi나 모바일 네트워크를 바꿔 [다시 다운로드]를 눌러 주세요.", "Could not verify the secure connection (TLS). Switch Wi-Fi or mobile network, then tap [Download again].", "无法验证安全连接（TLS）。请切换 Wi-Fi 或移动网络后点按 [重新下载]。", "セキュア接続（TLS）を確認できませんでした。Wi-Fi かモバイルネットワークを切り替えてから [再ダウンロード] を押してください。", "Не удалось проверить защищённое соединение (TLS). Переключите сеть Wi-Fi или мобильную и нажмите [Скачать снова].", "ตรวจสอบการเชื่อมต่อที่ปลอดภัย (TLS) ไม่ได้ ลองสลับ Wi‑Fi หรือเครือข่ายมือถือแล้วแตะ [ดาวน์โหลดอีกครั้ง]");
    row("update_clear_undo_title", "기록을 지웠어요", "History cleared", "已清除记录", "履歴を消去しました", "История очищена", "ล้างประวัติแล้ว");
    row("update_clear_undo_check_body", "확인 기록 {1}건을 지웠어요. 지금 [되돌리기]를 누르면 그대로 돌아옵니다(한 번만 되돌릴 수 있어요).", "Cleared {1} check record(s). Tap [Undo] now to bring them back exactly (you can undo only once).", "已清除 {1} 条检查记录。现在点按 [撤销] 即可原样恢复（只能撤销一次）。", "確認履歴 {1} 件を消去しました。今すぐ [元に戻す] を押すとそのまま戻ります（元に戻せるのは一度だけです）。", "Записей проверок очищено: {1}. Нажмите [Отменить] сейчас, чтобы вернуть их как были (отменить можно только один раз).", "ล้างประวัติการตรวจ {1} รายการแล้ว แตะ [ย้อนกลับ] ตอนนี้เพื่อคืนค่าเดิม (ย้อนกลับได้ครั้งเดียว)");
    row("update_clear_undo_dl_body", "다운로드 기록 {1}건을 지웠어요. 지금 [되돌리기]를 누르면 그대로 돌아옵니다(한 번만 되돌릴 수 있어요).", "Cleared {1} download record(s). Tap [Undo] now to bring them back exactly (you can undo only once).", "已清除 {1} 条下载记录。现在点按 [撤销] 即可原样恢复（只能撤销一次）。", "ダウンロード履歴 {1} 件を消去しました。今すぐ [元に戻す] を押すとそのまま戻ります（元に戻せるのは一度だけです）。", "Записей загрузок очищено: {1}. Нажмите [Отменить] сейчас, чтобы вернуть их как были (отменить можно только один раз).", "ล้างประวัติการดาวน์โหลด {1} รายการแล้ว แตะ [ย้อนกลับ] ตอนนี้เพื่อคืนค่าเดิม (ย้อนกลับได้ครั้งเดียว)");
    row("update_undo_btn", "되돌리기", "Undo", "撤销", "元に戻す", "Отменить", "ย้อนกลับ");
    row("update_undo_check_done_toast", "확인 기록 {1}건을 되돌렸습니다.", "Restored {1} check record(s).", "已恢复 {1} 条检查记录。", "確認履歴 {1} 件を元に戻しました。", "Восстановлено записей проверок: {1}.", "คืนค่าประวัติการตรวจ {1} รายการแล้ว");
    row("update_undo_dl_done_toast", "다운로드 기록 {1}건을 되돌렸습니다.", "Restored {1} download record(s).", "已恢复 {1} 条下载记录。", "ダウンロード履歴 {1} 件を元に戻しました。", "Восстановлено записей загрузок: {1}.", "คืนค่าประวัติการดาวน์โหลด {1} รายการแล้ว");
    row("update_undo_missing_toast", "되돌릴 기록이 없습니다.", "Nothing to restore.", "没有可恢复的记录。", "元に戻せる履歴がありません。", "Восстанавливать нечего.", "ไม่มีประวัติให้คืนค่า");
    // ---- v0.1.40: 다운로드 5건 기본 접힘 · 요약 필터 상태 줄·분류 바로가기 · 설치 직전 호환성 검사 ----
    row("update_next_other", "일시적인 오류일 수 있어요. 잠시 뒤 [업데이트 확인]을 다시 눌러 주세요.", "This may be a temporary error. Tap [Check for updates] again shortly.", "可能是临时错误。请稍后再点按 [检查更新]。", "一時的なエラーかもしれません。しばらくしてから [アップデートを確認] をもう一度押してください。", "Возможно, это временная ошибка. Нажмите [Проверить обновления] ещё раз чуть позже.", "อาจเป็นข้อผิดพลาดชั่วคราว ลองแตะ [ตรวจสอบอัปเดต] อีกครั้งในอีกสักครู่");
    row("update_filter_shortcut_check", "확인 · {1}", "Check · {1}", "检查 · {1}", "確認 · {1}", "Проверка · {1}", "ตรวจสอบ · {1}");
    row("update_filter_shortcut_dl", "다운로드 · {1}", "Download · {1}", "下载 · {1}", "ダウンロード · {1}", "Загрузка · {1}", "ดาวน์โหลด · {1}");
    row("update_install_block_title", "업데이트를 설치할 수 없어요", "Can't install the update", "无法安装更新", "アップデートをインストールできません", "Не удалось установить обновление", "ติดตั้งอัปเดตไม่ได้");
    row("update_install_block_signer", "이전 버전과 서명 키가 다른 APK라서 덮어쓰기 설치가 안 됩니다. 앱 정보에서 제거한 뒤 새로 설치하세요.", "This APK is signed with a different key from the installed app, so it can't be installed over it. Remove the app from App info and install fresh.", "该 APK 的签名密钥与已安装版本不同，无法覆盖安装。请在应用信息中卸载后重新安装。", "以前のバージョンと署名キーが異なる APK のため上書きインストールできません。アプリ情報から削除して新規にインストールしてください。", "Ключ подписи этого APK отличается от установленного приложения — обновить поверх нельзя. Удалите приложение в сведениях о приложении и установите заново.", "APK นี้ใช้คีย์ลงนามต่างจากเวอร์ชันที่ติดตั้ง จึงติดตั้งทับไม่ได้ ให้ถอนการติดตั้งจากข้อมูลแอปแล้วติดตั้งใหม่");
    row("update_install_block_downgrade", "받아 둔 업데이트의 버전 코드가 설치된 앱보다 낮아요(다운그레이드). [업데이트 확인]으로 최신 버전을 다시 받아 주세요.", "The downloaded update's version code is lower than the installed app (downgrade). Tap [Check for updates] to download the latest version again.", "已下载更新的版本代码低于已安装的应用（降级）。请点按 [检查更新] 重新下载最新版本。", "ダウンロード済みのアップデートのバージョンコードがインストール済みアプリより低いです（ダウングレード）。[アップデートを確認] で最新版をダウンロードし直してください。", "Код версии загруженного обновления ниже установленного приложения (откат). Нажмите [Проверить обновления], чтобы снова скачать последнюю версию.", "รหัสเวอร์ชันของอัปเดตที่ดาวน์โหลดมาต่ำกว่าแอปที่ติดตั้ง (ดาวน์เกรด) แตะ [ตรวจสอบอัปเดต] เพื่อดาวน์โหลดเวอร์ชันล่าสุดอีกครั้ง");
    row("update_install_block_package", "받아 둔 파일이 이 앱(PadRemote)의 APK가 아니에요. [파일 지우기]로 지우고 다시 내려받아 주세요.", "The downloaded file is not a PadRemote APK. Delete it with [Delete file] and download it again.", "已下载的文件不是 PadRemote 的 APK。请用 [删除文件] 删除后重新下载。", "ダウンロード済みのファイルは PadRemote の APK ではありません。[ファイルを削除] で削除してダウンロードし直してください。", "Загруженный файл — не APK приложения PadRemote. Удалите его кнопкой [Удалить файл] и скачайте заново.", "ไฟล์ที่ดาวน์โหลดไม่ใช่ APK ของ PadRemote ให้ลบด้วย [ลบไฟล์] แล้วดาวน์โหลดใหม่");
    row("update_install_short_signer", "서명 키가 달라 덮어쓰기 설치를 할 수 없어요", "Different signing key — can't install over the current app", "签名密钥不同，无法覆盖安装", "署名キーが異なるため上書きインストールできません", "Другой ключ подписи — установить поверх нельзя", "คีย์ลงนามต่างกัน จึงติดตั้งทับไม่ได้");
    row("update_install_short_downgrade", "다운그레이드라 설치할 수 없어요", "Downgrade — can't install", "属于降级，无法安装", "ダウングレードのためインストールできません", "Откат версии — установить нельзя", "เป็นดาวน์เกรด จึงติดตั้งไม่ได้");
    row("update_install_short_package", "다른 앱의 APK라 설치할 수 없어요", "Not a PadRemote APK — can't install", "不是本应用的 APK，无法安装", "別のアプリの APK のためインストールできません", "APK другого приложения — установить нельзя", "เป็น APK ของแอปอื่น จึงติดตั้งไม่ได้");
    row("update_summary_clear_checks", "확인 기록 지우기", "Clear check records", "清空检查记录", "確認履歴を消去", "Очистить проверки", "ล้างประวัติการตรวจ");
    row("update_summary_clear_downloads", "다운로드 기록 지우기", "Clear download records", "清空下载记录", "ダウンロード履歴を消去", "Очистить загрузки", "ล้างประวัติดาวน์โหลด");
    row("update_diag_dl_counts", "다운로드 건수", "Download counts", "下载次数", "ダウンロード件数", "Счётчики загрузок", "จำนวนการดาวน์โหลด");
    row("grp_a11y_open", "{1} 그룹, {2}, 펼쳐짐. 눌러서 접기", "{1} group, {2}, expanded. Tap to collapse", "{1} 分组，{2}，已展开。点按收起", "{1} グループ、{2}、開いています。タップで閉じる", "Группа {1}, {2}, раскрыта. Нажмите, чтобы свернуть", "กลุ่ม {1}, {2}, ขยายอยู่ แตะเพื่อยุบ");
    row("grp_a11y_closed", "{1} 그룹, {2}, 접힘. 눌러서 펼치기", "{1} group, {2}, collapsed. Tap to expand", "{1} 分组，{2}，已收起。点按展开", "{1} グループ、{2}、閉じています。タップで開く", "Группа {1}, {2}, свёрнута. Нажмите, чтобы раскрыть", "กลุ่ม {1}, {2}, ยุบอยู่ แตะเพื่อขยาย");
    row("grp_conn_unset", "PC 미설정", "PC not set", "未设置 PC", "PC 未設定", "ПК не задан", "ยังไม่ได้ตั้ง PC");
    row("grp_pad_sub", "감도 {1}/{2}%", "Sens {1}/{2}%", "灵敏度 {1}/{2}%", "感度 {1}/{2}%", "Чувств. {1}/{2}%", "ความไว {1}/{2}%");
    row("grp_glass_sub", "하단 {1}% · 카드 {2}%", "Dock {1}% · card {2}%", "底栏 {1}% · 卡片 {2}%", "ドック {1}% · カード {2}%", "Док {1}% · карта {2}%", "แถบล่าง {1}% · การ์ด {2}%");
    row("grp_lang_auto", "자동 ({1})", "Auto ({1})", "自动（{1}）", "自動 ({1})", "Авто ({1})", "อัตโนมัติ ({1})");
    row("grp_info_sub", "v{1} · 권한 {2}개", "v{1} · {2} perms", "v{1} · {2} 个权限", "v{1} · 権限 {2} 個", "v{1} · прав {2}", "v{1} · สิทธิ์ {2} รายการ");
    row("grp_update_new", "새 버전 v{1}", "New v{1}", "新版本 v{1}", "新版本 v{1}", "Новая v{1}", "เวอร์ชันใหม่ v{1}");
    row("keylock_combo_unsupported", "이 키는 수정 키 조합 대상이 아니어서 잠금을 해제했어요", "This key has no modifier combination, so the lock was released", "此键不支持修饰键组合，已解除锁定", "このキーは修飾キーとの組み合わせ対象外のため、ロックを解除しました", "Для этой клавиши нет сочетания с модификатором — блокировка снята", "ปุ่มนี้ไม่มีการรวมกับปุ่มควบคุม จึงปลดล็อกแล้ว");
    // ---- v0.1.19: home-screen media widget ----
    row("widget_label", "PadRemote 미디어", "PadRemote Media", "PadRemote 媒体", "PadRemote メディア", "PadRemote Медиа", "PadRemote มีเดีย");
    row("widget_desc", "이전 · 재생/일시정지 · 다음 — 고른 PC 한 대만 제어해요", "Previous · Play/Pause · Next — controls one chosen PC", "上一首 · 播放/暂停 · 下一首 — 只控制所选的一台 PC", "前へ · 再生/一時停止 · 次へ — 選んだ PC 1 台だけを操作", "Назад · Пауза · Вперёд — управляет одним выбранным ПК", "ก่อนหน้า · เล่น/หยุด · ถัดไป — ควบคุม PC ที่เลือกไว้เครื่องเดียว");
    row("widget_prev", "이전", "Prev", "上一首", "前へ", "Назад", "ก่อนหน้า");
    row("widget_play_pause", "재생·일시정지", "Play/Pause", "播放/暂停", "再生/一時停止", "Пауза", "เล่น/หยุด");
    row("widget_next", "다음", "Next", "下一首", "次へ", "Вперёд", "ถัดไป");
    row("widget_status_idle", "탭해서 재생 조작", "Tap to control playback", "点按控制播放", "タップして再生を操作", "Нажмите для управления", "แตะเพื่อควบคุมการเล่น");
    row("widget_status_sending", "보내는 중…", "Sending…", "发送中…", "送信中…", "Отправка…", "กำลังส่ง…");
    row("widget_status_sent", "전송됨", "Sent", "已发送", "送信済み", "Отправлено", "ส่งแล้ว");
    row("widget_status_need_check", "연결 확인 필요", "Check connection", "需要检查连接", "接続を確認してください", "Проверьте подключение", "ต้องตรวจการเชื่อมต่อ");
    row("widget_status_unset", "위젯 PC를 선택하세요", "Pick a widget PC", "请选择小部件 PC", "ウィジェットの PC を選択してください", "Выберите ПК для виджета", "เลือก PC สำหรับวิดเจ็ต");
    row("widget_status_missing", "PC를 다시 설정하세요", "Set the PC up again", "请重新设置 PC", "PC を再設定してください", "Настройте ПК заново", "ตั้งค่า PC ใหม่อีกครั้ง");
    row("widget_target_none", "PC 선택 안 됨", "No PC chosen", "未选择 PC", "PC 未選択", "ПК не выбран", "ยังไม่ได้เลือก PC");
    row("widget_target_sec", "홈 화면 위젯 PC", "Home widget PC", "主屏幕小部件 PC", "ホーム画面ウィジェットの PC", "ПК для виджета", "PC ของวิดเจ็ตหน้าจอหลัก");
    row("widget_target_caption", "홈 화면 미디어 위젯(이전 · 재생/일시정지 · 다음)이 제어할 PC 한 대를 고르세요. 앱에서 다른 PC를 선택해도 위젯은 이 PC만 제어하고, 지워지면 다른 PC로 바꾸지 않고 다시 설정을 안내해요.", "Pick the one PC the home-screen media widget (Prev · Play/Pause · Next) controls. Switching the active PC in the app does not change the widget, and a removed PC is never swapped for another — the widget asks you to set it up again.", "选择主屏幕媒体小部件（上一首 · 播放/暂停 · 下一首）控制的一台 PC。即使应用中切换了其他 PC，小部件也只控制这台；若被删除，不会换成别的 PC，而是提示重新设置。", "ホーム画面のメディアウィジェット（前へ・再生/一時停止・次へ）が操作する PC を 1 台選びます。アプリで別の PC を選んでもウィジェットはこの PC だけを操作し、削除された場合は別の PC に切り替えず再設定を案内します。", "Выберите один ПК для медиа-виджета (Назад · Пауза · Вперёд). Смена активного ПК в приложении не меняет виджет, а удалённый ПК не заменяется другим — виджет попросит настроить его заново.", "เลือก PC หนึ่งเครื่องให้วิดเจ็ตมีเดียบนหน้าจอหลัก (ก่อนหน้า · เล่น/หยุด · ถัดไป) ควบคุม แม้สลับ PC ในแอป วิดเจ็ตก็ควบคุมเฉพาะเครื่องนี้ และถ้าถูกลบจะไม่สลับไปเครื่องอื่นแต่จะบอกให้ตั้งค่าใหม่");
    row("widget_target_set_toast", "{1} — 홈 화면 위젯 대상으로 선택했어요", "{1} — chosen as the home widget target", "已选择 {1} 作为主屏幕小部件目标", "{1} をホーム画面ウィジェットの対象にしました", "{1} выбран целью виджета", "เลือก {1} เป็นเป้าหมายวิดเจ็ตแล้ว");
    // ---- v0.1.20: 1×1 connection status widget + update card notes/size/pending meta + pairing token guidance ----
    row("status_widget_label", "PadRemote 연결 상태", "PadRemote Status", "PadRemote 连接状态", "PadRemote 接続状態", "PadRemote Статус", "PadRemote สถานะเชื่อมต่อ");
    row("status_widget_desc", "고른 PC 한 대의 응답 시간(ms) · 연결 확인 필요 — 탭하면 연결·설정으로 이동해요", "Round-trip time (ms) to one chosen PC, or Check connection — tap to open connection & settings", "所选一台 PC 的响应时间（ms）或需要检查连接 — 点按前往连接与设置", "選んだ PC 1 台の応答時間 (ms) · 接続を確認してください — タップで接続・設定へ", "Время отклика (мс) выбранного ПК или «Проверьте подключение» — нажатие открывает подключение и настройки", "เวลาตอบสนอง (ms) ของ PC ที่เลือก · ต้องตรวจการเชื่อมต่อ — แตะเพื่อไปที่การเชื่อมต่อและการตั้งค่า");
    row("status_widget_ms", "{1} ms", "{1} ms", "{1} ms", "{1} ms", "{1} мс", "{1} ms");
    row("status_widget_checking", "확인 중…", "Checking…", "检查中…", "確認中…", "Проверка…", "กำลังตรวจ…");
    row("status_widget_idle", "탭해서 확인", "Tap to check", "点按检查", "タップして確認", "Нажмите, чтобы проверить", "แตะเพื่อตรวจ");
    row("status_widget_caption", "1×1 연결 상태 위젯은 위에서 고른 PC 한 대에 /api/status로 응답 시간(ms)을 물어요. 응답이 없으면 '연결 확인 필요'로 표시하고, 탭하면 앱의 연결·설정으로 이동해요.", "The 1×1 status widget asks one chosen PC for its /api/status round-trip time (ms). No answer shows 'Check connection'; a tap opens the app's connection & settings.", "1×1 状态小部件会向所选的一台 PC 请求 /api/status 响应时间（ms）。无响应时显示“需要检查连接”，点按可前往应用的连接与设置。", "1×1 接続状態ウィジェットは選んだ PC 1 台に /api/status の応答時間 (ms) を問い合わせます。応答がなければ「接続を確認してください」と表示し、タップでアプリの接続・設定へ移動します。", "Виджет состояния 1×1 запрашивает у выбранного ПК время отклика /api/status (мс). Без ответа — «Проверьте подключение»; нажатие открывает подключение и настройки приложения.", "วิดเจ็ตสถานะ 1×1 ถามเวลาตอบสนอง /api/status (ms) จาก PC ที่เลือกไว้ หากไม่ตอบจะแสดง 'ต้องตรวจการเชื่อมต่อ' และแตะเพื่อไปที่การเชื่อมต่อและการตั้งค่าของแอป");
    row("update_notes_summary", "릴리스 노트 요약: {1}", "Release notes: {1}", "发布说明摘要：{1}", "リリースノート要約: {1}", "Заметки к релизу: {1}", "สรุปบันทึกรีลีส: {1}");
    row("update_apk_size", "최신 APK 크기: {1}", "Latest APK size: {1}", "最新 APK 大小：{1}", "最新 APK サイズ: {1}", "Размер последнего APK: {1}", "ขนาด APK ล่าสุด: {1}");
    row("update_pending_meta", "대기 APK: {1} · 버전 코드 {2} · minSdk {3} · {4}", "Pending APK: {1} · version code {2} · minSdk {3} · {4}", "待安装 APK：{1} · 版本代码 {2} · minSdk {3} · {4}", "待機 APK: {1} · バージョンコード {2} · minSdk {3} · {4}", "Ожидающий APK: {1} · код версии {2} · minSdk {3} · {4}", "APK ที่รอติดตั้ง: {1} · รหัสเวอร์ชัน {2} · minSdk {3} · {4}");
    row("update_pending_warn_minsdk", "이 APK는 Android API {1} 이상이 필요해 이 기기(API {2})에는 설치할 수 없어요.", "This APK needs Android API {1} or newer, so it can't be installed on this device (API {2}).", "此 APK 需要 Android API {1} 或更高版本，无法安装到本机（API {2}）。", "この APK は Android API {1} 以上が必要なため、この端末 (API {2}) にはインストールできません。", "Этот APK требует Android API {1} или новее, поэтому его нельзя установить на это устройство (API {2}).", "APK นี้ต้องใช้ Android API {1} ขึ้นไป จึงติดตั้งบนเครื่องนี้ (API {2}) ไม่ได้");
    row("update_pending_warn_same", "이미 설치된 버전과 versionCode가 같아요({1}). 설치해도 버전이 바뀌지 않아요.", "The versionCode matches the installed app ({1}), so installing won't change the version.", "与已安装版本的 versionCode 相同（{1}），安装后版本不会改变。", "インストール済みの版と同じ versionCode ({1}) なので、インストールしても版は変わりません。", "Код версии совпадает с установленным приложением ({1}), поэтому установка ничего не изменит.", "versionCode เท่ากับเวอร์ชันที่ติดตั้งอยู่ ({1}) จึงติดตั้งแล้วเวอร์ชันจะไม่เปลี่ยน");
    row("update_dl_meta_line", "대기 APK 정보 · {1}", "Pending APK info · {1}", "待安装 APK 信息 · {1}", "待機 APK 情報 · {1}", "Данные ожидающего APK · {1}", "ข้อมูล APK รอติดตั้ง · {1}");
    // ---- v0.1.42: TLS 전용 분류 칩 · 요약 다운로드 분류 줄 · 차단된 대기 APK 카드/접근성 ----
    row("update_dl_class_tls", "TLS", "TLS", "TLS", "TLS", "TLS", "TLS");
    row("update_summary_dl_classes", "다운로드 실패 분류 · {1}", "Download failure classes · {1}", "下载失败分类 · {1}", "ダウンロード失敗分類 · {1}", "Ошибки загрузки · {1}", "ความล้มเหลวดาวน์โหลด · {1}");
    row("update_install_blocked_btn", "설치할 수 없어요", "Can't install", "无法安装", "インストールできません", "Установить нельзя", "ติดตั้งไม่ได้");
    row("update_pending_delete_hint", "[파일 지우기]로 지우고 공식 릴리스를 다시 확인해 주세요.", "Delete it with [Delete file] and check the official release again.", "请用 [删除文件] 删除后重新确认官方发布。", "[ファイルを削除] で削除し、公式リリースをもう一度確認してください。", "Удалите его через [Удалить файл] и ещё раз проверьте официальный релиз.", "ลบด้วย [ลบไฟล์] แล้วตรวจสอบรีลีสทางการอีกครั้ง");
    row("update_summary_shortcut_a11y", "필터 적용: {1}", "Apply filter: {1}", "应用筛选：{1}", "フィルターを適用: {1}", "Применить фильтр: {1}", "ใช้ตัวกรอง: {1}");
    // ---- v0.1.43: 저장 공간 정리 안내(UpdateStorage) · 요약 건수 줄 최적화(summaryCountsLine) ----
    row("update_storage_title", "저장 공간 정리", "Storage cleanup", "存储空间清理", "ストレージ整理", "Очистка хранилища", "จัดการพื้นที่จัดเก็บ");
    row("update_storage_pending", "받아 둔 업데이트 파일 {1}", "Downloaded update file {1}", "已下载的更新文件 {1}", "ダウンロード済みのアップデートファイル {1}", "Загруженный файл обновления {1}", "ไฟล์อัปเดตที่โหลดไว้ {1}");
    row("update_storage_leftovers", "오래된 .idsig/.part {1}건 {2}", "old .idsig/.part: {1} file(s), {2}", "旧的 .idsig/.part {1} 个，共 {2}", "古い .idsig/.part {1} 件 {2}", "старые .idsig/.part: {1} шт., {2}", ".idsig/.part เก่า {1} ไฟล์ {2}");
    row("update_storage_none_left", "오래된 .idsig/.part 없음", "no old .idsig/.part", "没有旧的 .idsig/.part", "古い .idsig/.part なし", "старых .idsig/.part нет", "ไม่มี .idsig/.part เก่า");
    row("update_storage_clean_btn", "오래된 파일 정리", "Clean old files", "清理旧文件", "古いファイルを整理", "Очистить старые файлы", "ล้างไฟล์เก่า");
    row("update_storage_clean_a11y", "오래된 .idsig·.part 파일 {1}건 ({2}) 정리", "Clean {1} old .idsig/.part file(s) ({2})", "清理 {1} 个旧的 .idsig/.part 文件（{2}）", "古い .idsig/.part ファイル {1} 件 ({2}) を整理", "Очистить старые файлы .idsig/.part: {1} ({2})", "ล้างไฟล์ .idsig/.part เก่า {1} ไฟล์ ({2})");
    row("update_storage_toast_none", "정리할 오래된 파일이 없어요.", "There are no old files to clean.", "没有可清理的旧文件。", "整理する古いファイルはありません。", "Нет старых файлов для очистки.", "ไม่มีไฟล์เก่าให้ล้าง");
    row("update_storage_toast_failed", "오래된 파일을 지우지 못했습니다", "Could not delete the old files", "无法删除旧文件", "古いファイルを削除できませんでした", "Не удалось удалить старые файлы", "ลบไฟล์เก่าไม่สำเร็จ");
    row("update_storage_toast_partial", "오래된 파일 {1}건 정리 · {2}건은 지우지 못했습니다", "Cleaned {1} old file(s) · {2} could not be deleted", "已清理 {1} 个旧文件 · {2} 个无法删除", "古いファイル {1} 件を整理 · {2} 件は削除できませんでした", "Очищено старых файлов: {1} · не удалось удалить: {2}", "ล้างไฟล์เก่าแล้ว {1} ไฟล์ · ลบไม่ได้ {2} ไฟล์");
    row("update_storage_toast_cleaned", "오래된 파일 {1}건 · {2}를 정리했습니다", "Cleaned {1} old file(s) · {2}", "已清理 {1} 个旧文件 · {2}", "古いファイル {1} 件 · {2} を整理しました", "Очищено старых файлов: {1} · {2}", "ล้างไฟล์เก่าแล้ว {1} ไฟล์ · {2}");
    row("update_notes_more", "더 보기", "Show more", "展开更多", "もっと見る", "Показать больше", "แสดงเพิ่มเติม");
    row("update_notes_less", "접기", "Show less", "收起", "折りたたむ", "Свернуть", "ย่อ");
    row("update_signer_fingerprint", "서명 키 지문: {1}", "Signing key fingerprint: {1}", "签名密钥指纹：{1}", "署名キーの指紋: {1}", "Отпечаток ключа подписи: {1}", "ลายนิ้วมือคีย์ลงนาม: {1}");
    row("update_pending_signer_fingerprint", "대기 APK 서명 키 지문: {1}", "Pending APK signing key: {1}", "待安装 APK 签名密钥指纹：{1}", "待機 APK の署名キー指紋: {1}", "Отпечаток ключа ожидающего APK: {1}", "ลายนิ้วมือคีย์ลงนามของ APK ที่รอติดตั้ง: {1}");
    row("update_release_page_btn", "릴리스 페이지 열기", "Open release page", "打开发布页面", "リリースページを開く", "Открыть страницу релиза", "เปิดหน้ารีลีส");
    // ---- v0.1.23 (PadCTS v1.3.4 · PayCal v0.4.9 cross-patch): verified release page caption ----
    row("update_release_url", "릴리스 페이지: {1}", "Release page: {1}", "发布页面：{1}", "リリースページ: {1}", "Страница релиза: {1}", "หน้ารีลีส: {1}");
    // ---- v0.1.22: update card [주소 복사]/[공유] + pending SHA-256 full toggle ----
    row("update_copy_url_btn", "주소 복사", "Copy address", "复制地址", "アドレスをコピー", "Копировать адрес", "คัดลอกที่อยู่");
    row("update_share_btn", "공유", "Share", "分享", "共有", "Поделиться", "แชร์");
    row("update_share_subject", "PadRemote 릴리스 페이지", "PadRemote release page", "PadRemote 发布页面", "PadRemote リリースページ", "Страница релиза PadRemote", "หน้ารีลีส PadRemote");
    row("update_url_copied_toast", "릴리스 페이지 주소를 복사했어요", "Release page address copied", "已复制发布页面地址", "リリースページのアドレスをコピーしました", "Адрес страницы релиза скопирован", "คัดลอกที่อยู่หน้ารีลีสแล้ว");
    row("update_sha_show_btn", "SHA-256 전문 보기", "Show full SHA-256", "查看完整 SHA-256", "SHA-256 全体を表示", "Показать полный SHA-256", "แสดง SHA-256 ทั้งหมด");
    row("update_sha_hide_btn", "SHA-256 접기", "Hide SHA-256", "收起 SHA-256", "SHA-256 を隠す", "Скрыть SHA-256", "ซ่อน SHA-256");
    // ---- v0.1.22: short 6-digit one-time pairing code (issued on the PC /setup page) ----
    row("pair_busy", "6자리 코드 확인 중…", "Checking the 6-digit code…", "正在确认 6 位代码…", "6 桁のコードを確認中…", "Проверка 6-значного кода…", "กำลังตรวจรหัส 6 หลัก…");
    row("pair_ok_toast", "6자리 코드로 연결됐어요.", "Connected with the 6-digit code.", "已使用 6 位代码连接。", "6 桁のコードで接続しました。", "Подключено по 6-значному коду.", "เชื่อมต่อด้วยรหัส 6 หลักแล้ว");
    row("pair_err_invalid", "6자리 코드가 올바르지 않아요 (남은 시도 {1}회).", "That 6-digit code is incorrect ({1} tries left).", "6 位代码不正确（剩余 {1} 次）。", "6 桁のコードが正しくありません（残り {1} 回）。", "Неверный 6-значный код (осталось попыток: {1}).", "รหัส 6 หลักไม่ถูกต้อง (เหลืออีก {1} ครั้ง)");
    row("pair_err_expired", "코드가 만료됐어요 — PC 화면에서 새 6자리 코드를 받으세요.", "The code has expired — get a new 6-digit code on the PC screen.", "代码已过期 — 请在 PC 屏幕获取新的 6 位代码。", "コードの有効期限が切れました — PC 画面で新しい 6 桁コードを取得してください。", "Срок действия кода истёк — получите новый 6-значный код на экране ПК.", "รหัสหมดอายุแล้ว — รับรหัส 6 หลักใหม่ที่หน้าจอ PC");
    row("pair_err_used", "이미 사용한 코드예요 — PC 화면에서 새 6자리 코드를 받으세요.", "This code was already used — get a new 6-digit code on the PC screen.", "该代码已使用 — 请在 PC 屏幕获取新的 6 位代码。", "このコードは使用済みです — PC 画面で新しい 6 桁コードを取得してください。", "Код уже использован — получите новый 6-значный код на экране ПК.", "รหัสนี้ถูกใช้ไปแล้ว — รับรหัส 6 หลักใหม่ที่หน้าจอ PC");
    row("pair_err_attempts", "시도 횟수를 초과했어요 — PC 화면에서 새 6자리 코드를 받으세요.", "Too many attempts — get a new 6-digit code on the PC screen.", "尝试次数过多 — 请在 PC 屏幕获取新的 6 位代码。", "試行回数の上限を超えました — PC 画面で新しい 6 桁コードを取得してください。", "Слишком много попыток — получите новый 6-значный код на экране ПК.", "ลองผิดเกินจำนวนแล้ว — รับรหัส 6 หลักใหม่ที่หน้าจอ PC");
    row("pair_err_format", "6자리 숫자 코드를 입력하세요 (앞자리 0 포함).", "Enter the 6-digit numeric code (leading zeros included).", "请输入 6 位数字代码（包括开头的 0）。", "6 桁の数字コードを入力してください（先頭の 0 も含む）。", "Введите 6-значный числовой код (включая ведущие нули).", "กรอกรหัสตัวเลข 6 หลัก (รวมเลข 0 นำหน้า)");
    row("pair_err_old_server", "이 PC 서버는 6자리 코드를 지원하지 않아요 — PC 서버를 최신 버전으로 업데이트하세요.", "This PC server does not support 6-digit codes — update the PC server to the latest version.", "此 PC 服务器不支持 6 位代码 — 请将 PC 服务器更新到最新版本。", "この PC サーバーは 6 桁コードに対応していません — PC サーバーを最新版に更新してください。", "Сервер ПК не поддерживает 6-значные коды — обновите его.", "เซิร์ฟเวอร์ PC ไม่รองรับรหัส 6 หลัก — อัปเดตเซิร์ฟเวอร์ PC");
    row("pair_err_rate_limited", "시도가 너무 많아요 — 잠시 후 다시 시도하세요.", "Too many attempts — try again shortly.", "尝试太频繁 — 请稍后再试。", "試行が多すぎます — しばらくしてから再度お試しください。", "Слишком много попыток — повторите чуть позже.", "ลองมากเกินไป — โปรดลองใหม่อีกครั้งในภายหลัง");
    row("pair_err_network", "PC에 연결하지 못해 6자리 코드를 확인할 수 없어요.", "Could not reach the PC to check the 6-digit code.", "无法连接 PC，不能确认 6 位代码。", "PC に接続できないため 6 桁コードを確認できません。", "Не удалось связаться с ПК и проверить 6-значный код.", "เชื่อมต่อ PC ไม่ได้ จึงตรวจรหัส 6 หลักไม่ได้");
    row("pair_err_unknown", "6자리 코드를 확인하지 못했어요. 다시 시도하세요.", "Could not verify the 6-digit code. Try again.", "无法确认 6 位代码，请重试。", "6 桁コードを確認できませんでした。もう一度お試しください。", "Не удалось проверить 6-значный код. Повторите попытку.", "ตรวจรหัส 6 หลักไม่ได้ โปรดลองอีกครั้ง");
    row("token_err_short_code", "6자리 코드 또는 PC 화면의 32자리 페어링 토큰을 입력하세요.", "Enter the 6-digit code or the 32-character pairing token shown on the PC screen.", "请输入 6 位代码或 PC 屏幕上显示的 32 位配对令牌。", "6 桁のコード、または PC 画面の 32 文字のペアリングトークンを入力してください。", "Введите 6-значный код или 32-символьный токен с экрана ПК.", "ป้อนรหัส 6 หลัก หรือโทเคนจับคู่ 32 ตัวอักษรที่แสดงบนหน้าจอ PC");
    row("token_err_too_short", "페어링 토큰이 너무 짧아요 — PC 서버 화면의 32자리 토큰을 입력하세요.", "Pairing token is too short — enter the 32-character token shown on the PC server screen.", "配对令牌太短 — 请输入 PC 服务器屏幕上的 32 位令牌。", "ペアリングトークンが短すぎます — PC サーバー画面の 32 文字のトークンを入力してください。", "Токен слишком короткий — введите 32-символьный токен с экрана сервера ПК.", "โทเคนจับคู่สั้นเกินไป — ป้อนโทเคน 32 ตัวอักษรที่แสดงบนหน้าจอเซิร์ฟเวอร์ PC");
    row("token_err_too_long", "페어링 토큰이 너무 길어요 (최대 128자).", "Pairing token is too long (max 128 characters).", "配对令牌太长（最多 128 个字符）。", "ペアリングトークンが長すぎます（最大 128 文字）。", "Токен слишком длинный (максимум 128 символов).", "โทเคนจับคู่ยาวเกินไป (สูงสุด 128 ตัวอักษร)");
    row("token_err_chars", "페어링 토큰에는 공백 없이 영문·숫자·- _ . ~ 만 쓸 수 있어요.", "Pairing token may only use letters, digits and - _ . ~ (no spaces).", "配对令牌只能使用字母、数字和 - _ . ~（不能有空格）。", "ペアリングトークンには英数字と - _ . ~ のみ使えます（空白なし）。", "В токене допустимы только буквы, цифры и - _ . ~ (без пробелов).", "โทเคนจับคู่ใช้ได้เฉพาะตัวอักษร ตัวเลข และ - _ . ~ (ไม่มีช่องว่าง)");
    // ---- v0.1.19: unified numeric fields (tap to pick · step ±1 · direct keypad edit · explicit range error) ----
    row("num_err_range", "잘못된 값입니다 (허용 범위: {1})", "Invalid value (allowed range: {1})", "数值不正确（允许范围：{1}）", "正しくない値です（許容範囲: {1}）", "Недопустимое значение (допустимый диапазон: {1})", "ค่าผิด (ช่วงที่อนุญาต: {1})");
    row("num_err_empty", "값을 입력하세요 (허용 범위: {1})", "Enter a value (allowed range: {1})", "请输入数值（允许范围：{1}）", "値を入力してください（許容範囲: {1}）", "Введите значение (допустимый диапазон: {1})", "กรอกค่า (ช่วงที่อนุญาต: {1})");
    row("num_err_digits", "숫자만 입력하세요 (허용 범위: {1})", "Digits only (allowed range: {1})", "只能输入数字（允许范围：{1}）", "数字だけを入力してください（許容範囲: {1}）", "Только цифры (допустимый диапазон: {1})", "ใส่ตัวเลขเท่านั้น (ช่วงที่อนุญาต: {1})");
    row("num_dec", "1 줄이기", "Decrease by 1", "减 1", "1 減らす", "Уменьшить на 1", "ลด 1");
    row("num_inc", "1 늘리기", "Increase by 1", "加 1", "1 増やす", "Увеличить на 1", "เพิ่ม 1");
    row("num_pick", "숫자 선택기 열기", "Open number picker", "打开数字选择器", "数字選択器を開く", "Открыть выбор числа", "เปิดตัวเลือกตัวเลข");
    row("num_pick_btn", "선택", "Pick", "选择", "選択", "Выбор", "เลือก");
    row("num_direct_hint", "직접 입력 (숫자 키패드)", "Type a number", "直接输入（数字键盘）", "直接入力（数字キーパッド）", "Ввести число", "พิมพ์ตัวเลข");
    row("num_pick_title", "{1} 선택", "Choose {1}", "选择{1}", "{1} を選択", "Выбор: {1}", "เลือก {1}");
    row("num_pick_hint", "숫자를 눌러 키보드로 직접 입력하거나 휠·−/+로 1씩 조절하세요 (허용 범위: {1}).", "Tap the number to type it, or use the wheel · −/+ one step at a time (allowed range: {1}).", "点按数字可用键盘直接输入，或用滚轮 · −/+ 每次调 1（允许范围：{1}）。", "数字をタップするとキーボードで直接入力、ホイール・−/+ で 1 ずつ調整できます（許容範囲: {1}）。", "Нажмите на число, чтобы ввести его, или используйте колесо · −/+ по 1 (допустимый диапазон: {1}).", "แตะตัวเลขเพื่อพิมพ์ หรือใช้ล้อ · −/+ ปรับทีละ 1 (ช่วงที่อนุญาต: {1})");
    row("num_ok", "확인", "OK", "确定", "OK", "ОК", "ตกลง");
  }

  private Lang() {}

  // ---------------------------------------------------------------- language resolution

  /** True for one of the six supported language codes. */
  public static boolean isSupported(String code) {
    return code != null && SUPPORTED.contains(code);
  }

  /** Normalizes a saved menu choice: a supported code, or {@link #AUTO} for anything else. */
  public static String normalizeChoice(String choice) {
    if (choice == null) return AUTO;
    String c = choice.trim().toLowerCase(Locale.ROOT);
    return SUPPORTED.contains(c) ? c : AUTO;
  }

  /**
   * Maps a device locale tag (e.g. "ko-KR", "zh-CN", "zh_TW", "zh-Hans-CN") to one of the six
   * supported languages. Any other language or empty value falls back to English.
   */
  public static String fromLocale(String deviceLocale) {
    if (deviceLocale == null) return FALLBACK;
    String tag = deviceLocale.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    if (tag.isEmpty()) return FALLBACK;
    int dash = tag.indexOf('-');
    String base = dash < 0 ? tag : tag.substring(0, dash);
    // zh-CN / zh-TW / zh-Hans / zh-Hant / zh all share the "zh" translation.
    if ("zh".equals(base)) return "zh";
    if (SUPPORTED.contains(base)) return base;
    return FALLBACK;
  }

  /**
   * Resolves the active language: a valid manual choice wins; when the stored value is missing,
   * {@link #AUTO}, or unrecognized, the device locale decides (unsupported -> English).
   */
  public static String resolve(String savedChoice, String deviceLocale) {
    String choice = normalizeChoice(savedChoice);
    if (SUPPORTED.contains(choice)) return choice;
    return fromLocale(deviceLocale);
  }

  /** Reads the saved choice through a preference store, then resolves it like the activity. */
  public static String resolve(ChoiceStore store, String deviceLocale) {
    String saved = AUTO;
    if (store != null) {
      try {
        saved = store.getString(KEY, AUTO);
      } catch (RuntimeException ignored) {
        saved = AUTO;
      }
    }
    return resolve(saved, deviceLocale);
  }

  /** Self-name of a supported language shown in the LANGUAGE card (never translated). */
  public static String displayName(String code) {
    if ("ko".equals(code)) return "한국어";
    if ("en".equals(code)) return "English";
    if ("zh".equals(code)) return "中文";
    if ("ja".equals(code)) return "日本語";
    if ("ru".equals(code)) return "Русский";
    if ("th".equals(code)) return "ไทย";
    return FALLBACK;
  }

  // ---------------------------------------------------------------- active language + lookup

  /** Sets the language used by {@link #t(String)}/{@link #f(String, Object...)}. */
  public static void setLanguage(String code) {
    current = isSupported(code) ? code : FALLBACK;
  }

  public static String language() {
    return current;
  }

  public static String t(String key) {
    return t(current, key);
  }

  public static String f(String key, Object... args) {
    return format(t(current, key), args);
  }

  /** Translation of {@code key} in an explicit language (missing/empty falls back to English). */
  public static String t(String langCode, String key) {
    String[] row = TABLE.get(key);
    if (row == null) return key;
    int index = indexOf(langCode);
    String value = row[index];
    if (value == null || value.isEmpty()) value = row[EN];
    return value == null || value.isEmpty() ? key : value;
  }

  /**
   * Replaces {@code {1}…{n}} placeholders with the arguments in one left-to-right pass.
   *
   * <p>v0.1.3: the old loop called {@code String.replace} once per argument on the growing
   * result, so a free-form value that itself contained a later placeholder was substituted a
   * second time — a PC name of {@code {2}} in "PC: {1} ({2})" printed the endpoint twice.
   * Single-pass substitution leaves argument text untouched and treats {@code {0}}, {@code {01}}
   * and out-of-range indices as plain text.
   */
  public static String format(String pattern, Object... args) {
    if (pattern == null || args == null || args.length == 0) return pattern;
    StringBuilder out = null;
    int last = 0;
    int n = pattern.length();
    for (int i = 0; i < n; i++) {
      if (pattern.charAt(i) != '{') continue;
      int first = i + 1;
      if (first >= n || pattern.charAt(first) < '1' || pattern.charAt(first) > '9') continue;
      int j = first;
      int value = 0;
      int digits = 0;
      while (j < n && digits < 3 && pattern.charAt(j) >= '0' && pattern.charAt(j) <= '9') {
        value = value * 10 + (pattern.charAt(j) - '0');
        digits++;
        j++;
      }
      if (j >= n || pattern.charAt(j) != '}') continue;
      if (value < 1 || value > args.length) continue;
      if (out == null) out = new StringBuilder(n + 16);
      out.append(pattern, last, i);
      Object arg = args[value - 1];
      if (arg != null) out.append(String.valueOf(arg));
      last = j + 1;
      i = j;
    }
    if (out == null) return pattern;
    out.append(pattern, last, n);
    return out.toString();
  }

  private static int indexOf(String code) {
    if (code == null) return EN;
    switch (code) {
      case "ko":
        return KO;
      case "en":
        return EN;
      case "zh":
        return ZH;
      case "ja":
        return JA;
      case "ru":
        return RU;
      case "th":
        return TH;
      default:
        return EN;
    }
  }

  // ---------------------------------------------------------------- introspection (tests)

  public static int keyCount() {
    return TABLE.size();
  }

  public static List<String> keys() {
    return Collections.unmodifiableList(new ArrayList<>(TABLE.keySet()));
  }

  /** Translation of {@code key} for a language index (0..5 in SUPPORTED order), or null. */
  public static String raw(String key, int languageIndex) {
    String[] row = TABLE.get(key);
    if (row == null || languageIndex < 0 || languageIndex >= row.length) return null;
    return row[languageIndex];
  }
}
