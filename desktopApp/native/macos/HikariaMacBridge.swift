import AppKit
import AVFoundation
import CoreGraphics
import Foundation
import ServiceManagement
import UniformTypeIdentifiers
import UserNotifications

// MARK: - C Callback Types

public typealias HikariaTrayClickCb = @convention(c) (Int32) -> Void
public typealias HikariaNotifActionCb = @convention(c) (Int64, Int32) -> Void
public typealias HikariaNotifReplyCb = @convention(c) (Int64, UnsafePointer<CChar>?) -> Void
public typealias HikariaNotifAuthCb = @convention(c) (Int32) -> Void
public typealias HikariaFullscreenCb = @convention(c) (Int32) -> Void
public typealias HikariaThemeCb = @convention(c) (Int32) -> Void
public typealias HikariaPanelDoneCb = @convention(c) (UnsafePointer<CChar>?) -> Void
public typealias HikariaMicAuthCb = @convention(c) (Int32) -> Void

// MARK: - Shared Helpers

private func cStringCopy(_ str: String) -> UnsafeMutablePointer<CChar>? {
    return strdup(str)
}

private func jsonString(_ object: Any) -> String? {
    guard JSONSerialization.isValidJSONObject(object),
          let data = try? JSONSerialization.data(withJSONObject: object, options: []),
          let str = String(data: data, encoding: .utf8) else {
        return nil
    }
    return str
}

private func hasAppBundleId() -> Bool {
    let bundle = Bundle.main
    // CLI binaries inside a JDK's Contents/Home/bin/ can report a non-nil bundleIdentifier
    // while not being a real .app bundle, causing UNUserNotificationCenter/SMAppService to abort.
    guard bundle.bundleURL.standardizedFileURL.pathExtension.lowercased() == "app" else {
        return false
    }
    guard let bid = bundle.bundleIdentifier else { return false }
    return !bid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
}

private func runOnMainAsync(_ block: @escaping () -> Void) {
    if Thread.isMainThread {
        block()
    } else {
        DispatchQueue.main.async(execute: block)
    }
}

private func resolveAwtWindow(_ nsWindowPtr: Int64) -> NSWindow? {
    guard let app = NSApp else { return nil }
    if nsWindowPtr != 0 {
        for win in app.windows {
            let ptrVal = Int64(Int(bitPattern: Unmanaged.passUnretained(win).toOpaque()))
            if ptrVal == nsWindowPtr {
                return win
            }
            if let contentView = win.contentView {
                let viewPtr = Int64(Int(bitPattern: Unmanaged.passUnretained(contentView).toOpaque()))
                if viewPtr == nsWindowPtr {
                    return win
                }
            }
        }
    }
    if let key = app.keyWindow, key.canBecomeMain {
        return key
    }
    if let main = app.mainWindow {
        return main
    }
    if let awtWin = app.windows.last(where: { $0.isVisible && $0.canBecomeMain }) {
        return awtWin
    }
    return app.windows.last(where: { $0.canBecomeMain })
}

// MARK: - Tray State

private final class HikariaMenuTarget: NSObject {
    var onClick: HikariaTrayClickCb?

    @objc func handleMenuClick(_ sender: NSMenuItem) {
        onClick?(Int32(sender.tag))
    }
}

private final class HikariaTrayController {
    static let shared = HikariaTrayController()

    var statusItem: NSStatusItem?
    let menuTarget = HikariaMenuTarget()
    var lastTooltip: String = "Hikaria 琉光"

    private lazy var radioOnImage: NSImage = {
        let size = NSSize(width: 10, height: 10)
        let img = NSImage(size: size, flipped: false) { _ in
            NSColor.labelColor.setFill()
            NSBezierPath(ovalIn: NSRect(x: 2.5, y: 2.5, width: 5, height: 5)).fill()
            return true
        }
        img.isTemplate = true
        return img
    }()

    func initTray(callback: HikariaTrayClickCb?) -> Int32 {
        menuTarget.onClick = callback
        runOnMainAsync {
            if self.statusItem == nil {
                let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
                item.button?.imagePosition = .imageOnly
                item.button?.toolTip = self.lastTooltip
                self.statusItem = item
            }
        }
        return 1
    }

    func setIcon(png2x: Data?, png3x: Data?, tooltip: String?) {
        let tip = tooltip ?? lastTooltip
        lastTooltip = tip
        runOnMainAsync {
            if self.statusItem == nil {
                self.statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
            }
            guard let item = self.statusItem, let button = item.button else { return }
            button.toolTip = tip

            let image = NSImage(size: NSSize(width: 18, height: 18))
            var addedRep = false
            if let data2x = png2x, let rep2x = NSBitmapImageRep(data: data2x) {
                rep2x.size = NSSize(width: 18, height: 18)
                image.addRepresentation(rep2x)
                addedRep = true
            }
            if let data3x = png3x, let rep3x = NSBitmapImageRep(data: data3x) {
                rep3x.size = NSSize(width: 18, height: 18)
                image.addRepresentation(rep3x)
                addedRep = true
            }
            if addedRep {
                image.isTemplate = false
                button.image = image
            }
        }
    }

    func updateMenu(jsonString: String) -> Int32 {
        guard let data = jsonString.data(using: .utf8),
              let nodes = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]] else {
            return 0
        }
        runOnMainAsync {
            if self.statusItem == nil {
                self.statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
            }
            guard let item = self.statusItem else { return }
            let menu = NSMenu()
            menu.autoenablesItems = false
            self.populateMenu(menu, nodes: nodes)
            item.menu = menu
        }
        return 1
    }

    private func populateMenu(_ menu: NSMenu, nodes: [[String: Any]]) {
        for node in nodes {
            let type = (node["type"] as? String) ?? "item"
            if type == "separator" {
                menu.addItem(NSMenuItem.separator())
                continue
            }
            let id = (node["id"] as? Int) ?? 0
            let label = (node["label"] as? String) ?? ""
            let enabled = (node["enabled"] as? Bool) ?? true
            let checked = (node["checked"] as? Bool) ?? false

            let menuItem = NSMenuItem(
                title: label,
                action: enabled && type != "submenu" ? #selector(HikariaMenuTarget.handleMenuClick(_:)) : nil,
                keyEquivalent: ""
            )
            menuItem.tag = id
            menuItem.isEnabled = enabled
            if enabled && type != "submenu" {
                menuItem.target = menuTarget
            }

            switch type {
            case "checkbox":
                menuItem.state = checked ? .on : .off
            case "radio":
                menuItem.onStateImage = radioOnImage
                menuItem.state = checked ? .on : .off
            case "submenu":
                let children = (node["children"] as? [[String: Any]]) ?? []
                let sub = NSMenu(title: label)
                sub.autoenablesItems = false
                populateMenu(sub, nodes: children)
                menuItem.submenu = sub
                menuItem.isEnabled = enabled && !children.isEmpty
            default:
                break
            }

            menu.addItem(menuItem)
        }
    }

    func destroy() {
        menuTarget.onClick = nil
        runOnMainAsync {
            if let item = self.statusItem {
                NSStatusBar.system.removeStatusItem(item)
                self.statusItem = nil
            }
        }
    }
}

// MARK: - UserNotifications Delegate

private final class HikariaNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = HikariaNotificationDelegate()

    static let messageCategoryId = "HIKARIA_MESSAGE_CATEGORY"
    static let simpleCategoryId = "HIKARIA_SIMPLE_CATEGORY"
    static let markReadActionId = "MARK_READ"
    static let inlineReplyActionId = "INLINE_REPLY"

    var actionCb: HikariaNotifActionCb?
    var replyCb: HikariaNotifReplyCb?
    var authCb: HikariaNotifAuthCb?
    private var initialized = false

    func configure(
        actionCb: HikariaNotifActionCb?,
        replyCb: HikariaNotifReplyCb?,
        authCb: HikariaNotifAuthCb?
    ) -> Int32 {
        guard hasAppBundleId() else { return 0 }
        self.actionCb = actionCb
        self.replyCb = replyCb
        self.authCb = authCb

        let center = UNUserNotificationCenter.current()
        center.delegate = self

        if !initialized {
            initialized = true
            let markRead = UNNotificationAction(
                identifier: Self.markReadActionId,
                title: "标为已读",
                options: []
            )
            let inlineReply = UNTextInputNotificationAction(
                identifier: Self.inlineReplyActionId,
                title: "回复",
                options: [],
                textInputButtonTitle: "发送",
                textInputPlaceholder: "发送回复…"
            )
            let messageCategory = UNNotificationCategory(
                identifier: Self.messageCategoryId,
                actions: [inlineReply, markRead],
                intentIdentifiers: [],
                options: []
            )
            let simpleCategory = UNNotificationCategory(
                identifier: Self.simpleCategoryId,
                actions: [],
                intentIdentifiers: [],
                options: []
            )
            center.setNotificationCategories([messageCategory, simpleCategory])
        }
        return 1
    }

    func requestAuth() {
        guard hasAppBundleId() else { return }
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            self.authCb?(granted ? 1 : 0)
        }
    }

    func sendNotification(
        id: String,
        threadId: String,
        roomId: Int64,
        title: String,
        body: String,
        categoryId: String,
        attachmentPaths: [String]
    ) -> Int32 {
        guard hasAppBundleId() else { return 0 }

        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        if !threadId.isEmpty {
            content.threadIdentifier = threadId
        }
        if roomId != 0 {
            content.userInfo = ["roomId": NSNumber(value: roomId)]
        }
        content.categoryIdentifier = categoryId.isEmpty ? Self.simpleCategoryId : categoryId

        var attachments: [UNNotificationAttachment] = []
        let tempDir = FileManager.default.temporaryDirectory
        for (idx, srcPath) in attachmentPaths.enumerated() {
            let trimmed = srcPath.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, FileManager.default.fileExists(atPath: trimmed) else { continue }
            let srcUrl = URL(fileURLWithPath: trimmed)
            let ext = srcUrl.pathExtension.isEmpty ? "png" : srcUrl.pathExtension
            let dstUrl = tempDir.appendingPathComponent("hikaria_notif_\(UUID().uuidString)_\(idx).\(ext)")
            do {
                try FileManager.default.copyItem(at: srcUrl, to: dstUrl)
                let attachment = try UNNotificationAttachment(
                    identifier: "att_\(idx)_\(UUID().uuidString)",
                    url: dstUrl,
                    options: nil
                )
                attachments.append(attachment)
            } catch {
                try? FileManager.default.removeItem(at: dstUrl)
            }
        }
        if !attachments.isEmpty {
            content.attachments = attachments
        }

        let req = UNNotificationRequest(identifier: id, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
        return 1
    }

    func removeById(_ id: String) {
        guard hasAppBundleId(), !id.isEmpty else { return }
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [id])
        center.removeDeliveredNotifications(withIdentifiers: [id])
    }

    func removeByThreadId(_ threadId: String) {
        guard hasAppBundleId(), !threadId.isEmpty else { return }
        let center = UNUserNotificationCenter.current()
        center.getDeliveredNotifications { notifications in
            let ids = notifications
                .filter { $0.request.content.threadIdentifier == threadId }
                .map { $0.request.identifier }
            if !ids.isEmpty {
                center.removeDeliveredNotifications(withIdentifiers: ids)
            }
        }
        center.getPendingNotificationRequests { requests in
            let ids = requests
                .filter { $0.content.threadIdentifier == threadId }
                .map { $0.identifier }
            if !ids.isEmpty {
                center.removePendingNotificationRequests(withIdentifiers: ids)
            }
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound, .list])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let userInfo = response.notification.request.content.userInfo
        let roomId = (userInfo["roomId"] as? NSNumber)?.int64Value ?? 0

        if response.actionIdentifier == Self.inlineReplyActionId,
           let textResponse = response as? UNTextInputNotificationResponse {
            let reply = textResponse.userText
            reply.withCString { cStr in
                self.replyCb?(roomId, cStr)
            }
        } else if response.actionIdentifier == Self.markReadActionId {
            actionCb?(roomId, 1)
        } else if response.actionIdentifier == UNNotificationDefaultActionIdentifier {
            runOnMainAsync {
                NSApp?.activate(ignoringOtherApps: true)
            }
            actionCb?(roomId, 0)
        }

        completionHandler()
    }
}

// MARK: - Window & Theme Observers

private final class HikariaWindowObserverManager {
    static let shared = HikariaWindowObserverManager()

    private var fullscreenTokens: [ObjectIdentifier: [NSObjectProtocol]] = [:]
    private var themeToken: NSObjectProtocol?
    private var themeCallback: HikariaThemeCb?
    private var cachedDarkTheme: Bool = false

    func configureWindow(
        nsWindowPtr: Int64,
        titleBarMode: Int32,
        isDark: Int32,
        followSystemTheme: Int32,
        fullscreenCb: HikariaFullscreenCb?
    ) -> Int32 {
        runOnMainAsync {
            guard let win = resolveAwtWindow(nsWindowPtr) else { return }

            if followSystemTheme != 0 {
                win.appearance = nil
            } else {
                win.appearance = NSAppearance(named: isDark != 0 ? .darkAqua : .aqua)
            }

            if titleBarMode == 0 {
                // NATIVE fused transparent titlebar
                win.styleMask.insert([.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView])
                win.titlebarAppearsTransparent = true
                win.titleVisibility = .hidden
                win.isMovableByWindowBackground = false
                win.hasShadow = true
                win.isOpaque = true
                if let layer = win.contentView?.layer {
                    layer.cornerRadius = 0
                }
            } else {
                // Frameless modes: keep shadow, rounded corners, and edge resizing
                win.styleMask.insert(.resizable)
                win.hasShadow = true
                win.isOpaque = false
                win.backgroundColor = .clear
                if let contentView = win.contentView {
                    contentView.wantsLayer = true
                    contentView.layer?.cornerRadius = 14.0
                    contentView.layer?.masksToBounds = true
                }
            }

            let key = ObjectIdentifier(win)
            if let old = self.fullscreenTokens.removeValue(forKey: key) {
                for token in old {
                    NotificationCenter.default.removeObserver(token)
                }
            }

            if let cb = fullscreenCb {
                let nc = NotificationCenter.default
                let t1 = nc.addObserver(forName: NSWindow.willEnterFullScreenNotification, object: win, queue: .main) { _ in
                    cb(1)
                }
                let t2 = nc.addObserver(forName: NSWindow.didEnterFullScreenNotification, object: win, queue: .main) { _ in
                    cb(1)
                }
                let t3 = nc.addObserver(forName: NSWindow.willExitFullScreenNotification, object: win, queue: .main) { _ in
                    cb(0)
                }
                let t4 = nc.addObserver(forName: NSWindow.didExitFullScreenNotification, object: win, queue: .main) { _ in
                    cb(0)
                }
                let tClose = nc.addObserver(forName: NSWindow.willCloseNotification, object: win, queue: .main) { [weak self] _ in
                    guard let self = self, let tokens = self.fullscreenTokens.removeValue(forKey: key) else { return }
                    for token in tokens {
                        NotificationCenter.default.removeObserver(token)
                    }
                }
                self.fullscreenTokens[key] = [t1, t2, t3, t4, tClose]
                cb(win.styleMask.contains(.fullScreen) ? 1 : 0)
            }
        }
        return 1
    }

    func computeIsDarkSync() -> Bool {
        if Thread.isMainThread, let app = NSApp {
            let match = app.effectiveAppearance.bestMatch(from: [.darkAqua, .aqua])
            cachedDarkTheme = (match == .darkAqua)
            return cachedDarkTheme
        }
        let style = UserDefaults.standard.string(forKey: "AppleInterfaceStyle") ?? ""
        cachedDarkTheme = style.caseInsensitiveCompare("Dark") == .orderedSame
        return cachedDarkTheme
    }

    func startThemeObserve(_ cb: HikariaThemeCb?) -> Int32 {
        themeCallback = cb
        stopThemeObserve(keepCallback: true)
        themeToken = DistributedNotificationCenter.default().addObserver(
            forName: NSNotification.Name("AppleInterfaceThemeChangedNotification"),
            object: nil,
            queue: .main
        ) { [weak self] _ in
            guard let self = self else { return }
            let dark = self.computeIsDarkSync()
            self.themeCallback?(dark ? 1 : 0)
        }
        return 1
    }

    func stopThemeObserve(keepCallback: Bool = false) {
        if let token = themeToken {
            DistributedNotificationCenter.default().removeObserver(token)
            themeToken = nil
        }
        if !keepCallback {
            themeCallback = nil
        }
    }
}

// MARK: - C ABI Exports

@_cdecl("hikaria_mac_bridge_version")
public func hikaria_mac_bridge_version() -> Int32 {
    return 1
}

@_cdecl("hikaria_mac_has_bundle_id")
public func hikaria_mac_has_bundle_id() -> Int32 {
    return hasAppBundleId() ? 1 : 0
}

@_cdecl("hikaria_mac_free_string")
public func hikaria_mac_free_string(_ ptr: UnsafeMutablePointer<CChar>?) {
    if let p = ptr {
        free(p)
    }
}

@_cdecl("hikaria_mac_free_bytes")
public func hikaria_mac_free_bytes(_ ptr: UnsafeMutableRawPointer?) {
    if let p = ptr {
        free(p)
    }
}

@_cdecl("hikaria_mac_activate_app")
public func hikaria_mac_activate_app() {
    runOnMainAsync {
        NSApp?.activate(ignoringOtherApps: true)
    }
}

@_cdecl("hikaria_mac_hide_app")
public func hikaria_mac_hide_app() {
    runOnMainAsync {
        NSApp?.hide(nil)
    }
}

@_cdecl("hikaria_mac_set_dock_badge")
public func hikaria_mac_set_dock_badge(_ labelUtf8: UnsafePointer<CChar>?) {
    let label = labelUtf8.map { String(cString: $0) } ?? ""
    runOnMainAsync {
        NSApp?.dockTile.badgeLabel = label.isEmpty ? nil : label
        NSApp?.dockTile.display()
    }
}

@_cdecl("hikaria_mac_request_user_attention")
public func hikaria_mac_request_user_attention(_ critical: Int32) {
    runOnMainAsync {
        let reqType: NSApplication.RequestUserAttentionType = critical != 0 ? .criticalRequest : .informationalRequest
        NSApp?.requestUserAttention(reqType)
    }
}

@_cdecl("hikaria_mac_tray_init")
public func hikaria_mac_tray_init(_ callback: HikariaTrayClickCb?) -> Int32 {
    return HikariaTrayController.shared.initTray(callback: callback)
}

@_cdecl("hikaria_mac_tray_set_icon")
public func hikaria_mac_tray_set_icon(
    _ png2x: UnsafePointer<UInt8>?,
    _ len2x: Int32,
    _ png3x: UnsafePointer<UInt8>?,
    _ len3x: Int32,
    _ tooltipUtf8: UnsafePointer<CChar>?
) -> Int32 {
    let data2x = (png2x != nil && len2x > 0) ? Data(bytes: png2x!, count: Int(len2x)) : nil
    let data3x = (png3x != nil && len3x > 0) ? Data(bytes: png3x!, count: Int(len3x)) : nil
    let tooltip = tooltipUtf8.map { String(cString: $0) }
    HikariaTrayController.shared.setIcon(png2x: data2x, png3x: data3x, tooltip: tooltip)
    return 1
}

@_cdecl("hikaria_mac_tray_update_menu")
public func hikaria_mac_tray_update_menu(_ menuJsonUtf8: UnsafePointer<CChar>?) -> Int32 {
    guard let ptr = menuJsonUtf8 else { return 0 }
    return HikariaTrayController.shared.updateMenu(jsonString: String(cString: ptr))
}

@_cdecl("hikaria_mac_tray_destroy")
public func hikaria_mac_tray_destroy() {
    HikariaTrayController.shared.destroy()
}

@_cdecl("hikaria_mac_notif_init")
public func hikaria_mac_notif_init(
    _ actionCb: HikariaNotifActionCb?,
    _ replyCb: HikariaNotifReplyCb?,
    _ authCb: HikariaNotifAuthCb?
) -> Int32 {
    return HikariaNotificationDelegate.shared.configure(
        actionCb: actionCb,
        replyCb: replyCb,
        authCb: authCb
    )
}

@_cdecl("hikaria_mac_notif_request_auth")
public func hikaria_mac_notif_request_auth() {
    HikariaNotificationDelegate.shared.requestAuth()
}

@_cdecl("hikaria_mac_notif_send")
public func hikaria_mac_notif_send(
    _ idUtf8: UnsafePointer<CChar>?,
    _ threadIdUtf8: UnsafePointer<CChar>?,
    _ roomId: Int64,
    _ titleUtf8: UnsafePointer<CChar>?,
    _ bodyUtf8: UnsafePointer<CChar>?,
    _ categoryUtf8: UnsafePointer<CChar>?,
    _ attachmentsJsonUtf8: UnsafePointer<CChar>?
) -> Int32 {
    let id = idUtf8.map { String(cString: $0) } ?? UUID().uuidString
    let threadId = threadIdUtf8.map { String(cString: $0) } ?? ""
    let title = titleUtf8.map { String(cString: $0) } ?? ""
    let body = bodyUtf8.map { String(cString: $0) } ?? ""
    let category = categoryUtf8.map { String(cString: $0) } ?? ""

    var attachmentPaths: [String] = []
    if let attPtr = attachmentsJsonUtf8,
       let attData = String(cString: attPtr).data(using: .utf8),
       let parsed = (try? JSONSerialization.jsonObject(with: attData)) as? [String] {
        attachmentPaths = parsed
    }

    return HikariaNotificationDelegate.shared.sendNotification(
        id: id,
        threadId: threadId,
        roomId: roomId,
        title: title,
        body: body,
        categoryId: category,
        attachmentPaths: attachmentPaths
    )
}

@_cdecl("hikaria_mac_notif_remove_by_id")
public func hikaria_mac_notif_remove_by_id(_ idUtf8: UnsafePointer<CChar>?) {
    guard let ptr = idUtf8 else { return }
    HikariaNotificationDelegate.shared.removeById(String(cString: ptr))
}

@_cdecl("hikaria_mac_notif_remove_by_thread")
public func hikaria_mac_notif_remove_by_thread(_ threadIdUtf8: UnsafePointer<CChar>?) {
    guard let ptr = threadIdUtf8 else { return }
    HikariaNotificationDelegate.shared.removeByThreadId(String(cString: ptr))
}

@_cdecl("hikaria_mac_window_configure")
public func hikaria_mac_window_configure(
    _ nsWindowPtr: Int64,
    _ titleBarMode: Int32,
    _ isDark: Int32,
    _ followSystemTheme: Int32,
    _ fullscreenCb: HikariaFullscreenCb?
) -> Int32 {
    return HikariaWindowObserverManager.shared.configureWindow(
        nsWindowPtr: nsWindowPtr,
        titleBarMode: titleBarMode,
        isDark: isDark,
        followSystemTheme: followSystemTheme,
        fullscreenCb: fullscreenCb
    )
}

@_cdecl("hikaria_mac_window_perform_zoom")
public func hikaria_mac_window_perform_zoom(_ nsWindowPtr: Int64) {
    runOnMainAsync {
        resolveAwtWindow(nsWindowPtr)?.performZoom(nil)
    }
}

@_cdecl("hikaria_mac_window_toggle_fullscreen")
public func hikaria_mac_window_toggle_fullscreen(_ nsWindowPtr: Int64) {
    runOnMainAsync {
        resolveAwtWindow(nsWindowPtr)?.toggleFullScreen(nil)
    }
}

@_cdecl("hikaria_mac_window_is_fullscreen")
public func hikaria_mac_window_is_fullscreen(_ nsWindowPtr: Int64) -> Int32 {
    guard Thread.isMainThread else { return 0 }
    return (resolveAwtWindow(nsWindowPtr)?.styleMask.contains(.fullScreen) == true) ? 1 : 0
}

@_cdecl("hikaria_mac_is_dark_theme")
public func hikaria_mac_is_dark_theme() -> Int32 {
    return HikariaWindowObserverManager.shared.computeIsDarkSync() ? 1 : 0
}

@_cdecl("hikaria_mac_theme_observe")
public func hikaria_mac_theme_observe(_ cb: HikariaThemeCb?) -> Int32 {
    return HikariaWindowObserverManager.shared.startThemeObserve(cb)
}

@_cdecl("hikaria_mac_theme_unobserve")
public func hikaria_mac_theme_unobserve() {
    HikariaWindowObserverManager.shared.stopThemeObserve(keepCallback: false)
}

@_cdecl("hikaria_mac_reveal_in_finder")
public func hikaria_mac_reveal_in_finder(_ pathUtf8: UnsafePointer<CChar>?) -> Int32 {
    guard let ptr = pathUtf8 else { return 0 }
    let path = String(cString: ptr)
    guard !path.isEmpty else { return 0 }
    let url = URL(fileURLWithPath: path)
    runOnMainAsync {
        NSWorkspace.shared.activateFileViewerSelecting([url])
    }
    return 1
}

@_cdecl("hikaria_mac_clipboard_write_image")
public func hikaria_mac_clipboard_write_image(
    _ gifBytes: UnsafePointer<UInt8>?,
    _ gifLen: Int32,
    _ pngBytes: UnsafePointer<UInt8>?,
    _ pngLen: Int32
) -> Int32 {
    let gifData = (gifBytes != nil && gifLen > 0) ? Data(bytes: gifBytes!, count: Int(gifLen)) : nil
    let pngData = (pngBytes != nil && pngLen > 0) ? Data(bytes: pngBytes!, count: Int(pngLen)) : nil
    guard gifData != nil || pngData != nil else { return 0 }

    let pb = NSPasteboard.general
    pb.clearContents()
    let item = NSPasteboardItem()
    var hasWritten = false

    if let gif = gifData {
        item.setData(gif, forType: NSPasteboard.PasteboardType("com.compuserve.gif"))
        hasWritten = true
    }
    if let png = pngData {
        item.setData(png, forType: .png)
        if let image = NSImage(data: png), let tiff = image.tiffRepresentation {
            item.setData(tiff, forType: .tiff)
        }
        hasWritten = true
    } else if let gif = gifData, let image = NSImage(data: gif), let tiff = image.tiffRepresentation {
        item.setData(tiff, forType: .tiff)
    }

    guard hasWritten else { return 0 }
    return pb.writeObjects([item]) ? 1 : 0
}

@_cdecl("hikaria_mac_clipboard_read_image")
public func hikaria_mac_clipboard_read_image(
    _ outPtr: UnsafeMutablePointer<UnsafeMutableRawPointer?>?,
    _ outLen: UnsafeMutablePointer<Int32>?,
    _ outMime: UnsafeMutablePointer<CChar>?,
    _ outMimeCap: Int32
) -> Int32 {
    guard let outPtr = outPtr, let outLen = outLen else { return 0 }
    outPtr.pointee = nil
    outLen.pointee = 0

    let pb = NSPasteboard.general
    let candidates: [(NSPasteboard.PasteboardType, String)] = [
        (NSPasteboard.PasteboardType("com.compuserve.gif"), "image/gif"),
        (.png, "image/png"),
        (NSPasteboard.PasteboardType("org.webmproject.webp"), "image/webp"),
        (NSPasteboard.PasteboardType("public.jpeg"), "image/jpeg"),
        (.tiff, "image/png"),
    ]

    var selectedData: Data?
    var selectedMime: String = ""

    for (pbType, mime) in candidates {
        if let raw = pb.data(forType: pbType), !raw.isEmpty {
            if pbType == .tiff {
                if let rep = NSBitmapImageRep(data: raw),
                   let png = rep.representation(using: .png, properties: [:]) {
                    selectedData = png
                    selectedMime = "image/png"
                    break
                }
            } else {
                selectedData = raw
                selectedMime = mime
                break
            }
        }
    }

    guard let finalData = selectedData, !finalData.isEmpty else { return 0 }
    guard let mem = malloc(finalData.count) else { return 0 }
    finalData.copyBytes(to: mem.assumingMemoryBound(to: UInt8.self), count: finalData.count)
    outPtr.pointee = mem
    outLen.pointee = Int32(finalData.count)

    if let mimeBuf = outMime, outMimeCap > 0 {
        let utf8 = Array(selectedMime.utf8)
        let copyLen = min(utf8.count, Int(outMimeCap) - 1)
        for i in 0..<copyLen {
            mimeBuf[i] = CChar(bitPattern: utf8[i])
        }
        mimeBuf[copyLen] = 0
    }
    return 1
}

@_cdecl("hikaria_mac_clipboard_read_files")
public func hikaria_mac_clipboard_read_files() -> UnsafeMutablePointer<CChar>? {
    let pb = NSPasteboard.general
    let options: [NSPasteboard.ReadingOptionKey: Any] = [.urlReadingFileURLsOnly: true]
    guard let urls = pb.readObjects(forClasses: [NSURL.self], options: options) as? [URL] else {
        return cStringCopy("[]")
    }
    let paths = urls.map { $0.standardizedFileURL.path }
    return cStringCopy(jsonString(paths) ?? "[]")
}

@_cdecl("hikaria_mac_open_panel_async")
public func hikaria_mac_open_panel_async(
    _ titleUtf8: UnsafePointer<CChar>?,
    _ multiSelection: Int32,
    _ directoriesOnly: Int32,
    _ extensionsCsvUtf8: UnsafePointer<CChar>?,
    _ doneCb: HikariaPanelDoneCb?
) {
    let title = titleUtf8.map { String(cString: $0) } ?? ""
    let extsCsv = extensionsCsvUtf8.map { String(cString: $0) } ?? ""

    runOnMainAsync {
        let panel = NSOpenPanel()
        if !title.isEmpty {
            panel.title = title
            panel.message = title
        }
        let isDir = directoriesOnly != 0
        panel.canChooseFiles = !isDir
        panel.canChooseDirectories = isDir
        panel.canCreateDirectories = isDir
        panel.allowsMultipleSelection = (!isDir && multiSelection != 0)

        if !isDir && !extsCsv.isEmpty {
            let utTypes = extsCsv
                .split(separator: ",")
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: ".")) }
                .filter { !$0.isEmpty }
                .compactMap { UTType(filenameExtension: $0) }
            if !utTypes.isEmpty {
                panel.allowedContentTypes = utTypes
                panel.allowsOtherFileTypes = true
            }
        }

        NSApp?.activate(ignoringOtherApps: true)
        let response = panel.runModal()
        let payload: [String: Any]
        if response == .OK {
            let paths = panel.urls.map { $0.standardizedFileURL.path }
            payload = ["cancelled": false, "paths": paths]
        } else {
            payload = ["cancelled": true, "paths": [String]()]
        }
        let json = jsonString(payload) ?? "{\"cancelled\":true,\"paths\":[]}"
        json.withCString { cStr in
            doneCb?(cStr)
        }
    }
}

@_cdecl("hikaria_mac_save_panel_async")
public func hikaria_mac_save_panel_async(
    _ titleUtf8: UnsafePointer<CChar>?,
    _ defaultNameUtf8: UnsafePointer<CChar>?,
    _ doneCb: HikariaPanelDoneCb?
) {
    let title = titleUtf8.map { String(cString: $0) } ?? "保存文件"
    let defaultName = defaultNameUtf8.map { String(cString: $0) } ?? ""

    runOnMainAsync {
        let panel = NSSavePanel()
        if !title.isEmpty {
            panel.title = title
        }
        if !defaultName.isEmpty {
            panel.nameFieldStringValue = defaultName
        }
        panel.canCreateDirectories = true

        NSApp?.activate(ignoringOtherApps: true)
        let response = panel.runModal()
        let payload: [String: Any]
        if response == .OK, let url = panel.url {
            payload = ["cancelled": false, "path": url.standardizedFileURL.path]
        } else {
            payload = ["cancelled": true, "path": ""]
        }
        let json = jsonString(payload) ?? "{\"cancelled\":true,\"path\":\"\"}"
        json.withCString { cStr in
            doneCb?(cStr)
        }
    }
}

@_cdecl("hikaria_mac_mic_auth_status")
public func hikaria_mac_mic_auth_status() -> Int32 {
    switch AVCaptureDevice.authorizationStatus(for: .audio) {
    case .notDetermined: return 0
    case .restricted: return 1
    case .denied: return 2
    case .authorized: return 3
    @unknown default: return -1
    }
}

@_cdecl("hikaria_mac_mic_request_access")
public func hikaria_mac_mic_request_access(_ cb: HikariaMicAuthCb?) {
    AVCaptureDevice.requestAccess(for: .audio) { granted in
        cb?(granted ? 1 : 0)
    }
}

@_cdecl("hikaria_mac_open_mic_settings")
public func hikaria_mac_open_mic_settings() -> Int32 {
    guard let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone") else {
        return 0
    }
    runOnMainAsync {
        NSWorkspace.shared.open(url)
    }
    return 1
}

@_cdecl("hikaria_mac_login_item_status")
public func hikaria_mac_login_item_status() -> Int32 {
    guard hasAppBundleId() else { return -1 }
    if #available(macOS 13.0, *) {
        switch SMAppService.mainApp.status {
        case .notRegistered: return 0
        case .enabled: return 1
        case .requiresApproval: return 2
        case .notFound: return -1
        @unknown default: return -1
        }
    }
    return -1
}

@_cdecl("hikaria_mac_login_item_set")
public func hikaria_mac_login_item_set(_ enabled: Int32) -> Int32 {
    guard hasAppBundleId() else { return -1 }
    if #available(macOS 13.0, *) {
        do {
            if enabled != 0 {
                try SMAppService.mainApp.register()
            } else {
                try SMAppService.mainApp.unregister()
            }
            return hikaria_mac_login_item_status()
        } catch {
            return -2
        }
    }
    return -1
}
