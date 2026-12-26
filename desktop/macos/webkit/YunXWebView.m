// WKWebView behind a small C API, called from Kotlin through JNA (ui/webkit/WebKitBridge.kt).
//
// Every function returns at once and does its work on the AppKit main thread; results arrive
// there through callbacks. Views are named by an id chosen by the caller, so a late call for a
// closed view does nothing.
#import <Cocoa/Cocoa.h>
#import <WebKit/WebKit.h>

typedef void (*yx_eval_callback)(int64_t request, const char *url, const char *result);
typedef void (*yx_text_callback)(int64_t request, const char *text);

#pragma mark - Views

/// AWT has no Edit menu, so the usual editing shortcuts have to be handled by the view itself.
@interface YXWebView : WKWebView
@end

@implementation YXWebView
- (BOOL)performKeyEquivalent:(NSEvent *)event {
    NSEventModifierFlags flags = event.modifierFlags & NSEventModifierFlagDeviceIndependentFlagsMask;
    flags &= ~NSEventModifierFlagCapsLock;
    NSResponder *focused = self.window.firstResponder;
    BOOL hasFocus = [focused isKindOfClass:NSView.class] && [(NSView *)focused isDescendantOf:self];
    if (hasFocus) {
        NSString *key = event.charactersIgnoringModifiers.lowercaseString;
        SEL action = NULL;
        if (flags == NSEventModifierFlagCommand) {
            NSDictionary<NSString *, NSString *> *actions =
                @{@"c": @"copy:", @"v": @"paste:", @"x": @"cut:", @"a": @"selectAll:", @"z": @"undo:"};
            if (actions[key]) action = NSSelectorFromString(actions[key]);
        } else if (flags == (NSEventModifierFlagCommand | NSEventModifierFlagShift) && [key isEqualToString:@"z"]) {
            action = NSSelectorFromString(@"redo:");
        }
        if (action && [NSApp sendAction:action to:focused from:self]) return YES;
    }
    return [super performKeyEquivalent:event];
}
@end

@interface YXPage : NSObject <WKUIDelegate, WKNavigationDelegate, NSWindowDelegate>
@property(strong) WKWebView *view;
/// Windows opened by the page, such as a QR-code login. They need their own window to report back.
@property(strong) NSMutableArray<NSWindow *> *popups;
/// Messages of the page that are still open.
@property(strong) NSMutableArray<NSWindow *> *messages;
@end

static NSMutableDictionary<NSNumber *, YXPage *> *pages;

static void on_main(dispatch_block_t work) {
    dispatch_async(dispatch_get_main_queue(), work);
}

static NSString *to_string(const char *text) {
    return text ? [NSString stringWithUTF8String:text] : nil;
}

/// Without this WKWebView's user agent lacks the Safari part, and some sites reject it.
static NSString *safari_user_agent_suffix(void) {
    NSString *version = [NSBundle bundleWithPath:@"/Applications/Safari.app"]
                            .infoDictionary[@"CFBundleShortVersionString"];
    return [NSString stringWithFormat:@"Version/%@ Safari/605.1.15", version ?: @"18.0"];
}

static void load_url(WKWebView *view, NSString *url) {
    NSURL *target = url ? [NSURL URLWithString:url] : nil;
    if (target) [view loadRequest:[NSURLRequest requestWithURL:target]];
}

@implementation YXPage
- (WKWebView *)webView:(WKWebView *)webView
    createWebViewWithConfiguration:(WKWebViewConfiguration *)configuration
               forNavigationAction:(WKNavigationAction *)action
                    windowFeatures:(WKWindowFeatures *)features {
    if (!webView.window) return nil;
    CGFloat width = features.width ? features.width.doubleValue : 900;
    CGFloat height = features.height ? features.height.doubleValue : 700;
    NSRect frame = NSMakeRect(0, 0, MIN(MAX(width, 320), 1600), MIN(MAX(height, 240), 1200));
    NSWindow *window = [[NSWindow alloc]
        initWithContentRect:frame
                  styleMask:NSWindowStyleMaskTitled | NSWindowStyleMaskClosable | NSWindowStyleMaskResizable
                    backing:NSBackingStoreBuffered
                      defer:NO];
    window.releasedWhenClosed = NO;
    window.delegate = self;
    YXWebView *popup = [[YXWebView alloc] initWithFrame:frame configuration:configuration];
    popup.UIDelegate = self;
    popup.navigationDelegate = self;
    window.contentView = popup;
    [window center];
    [window makeKeyAndOrderFront:nil];
    [self.popups addObject:window];
    return popup;
}

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    if (webView != self.view) webView.window.title = webView.title ?: @"";
}

- (void)webViewDidClose:(WKWebView *)webView {
    if (webView != self.view) [webView.window close];
}

- (void)windowWillClose:(NSNotification *)notification {
    [self.popups removeObject:notification.object];
}

- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView {
    [webView reload];
}

- (void)showMessage:(NSString *)message
            buttons:(NSArray<NSString *> *)buttons
               from:(WKWebView *)webView
         completion:(void (^)(BOOL accepted))completion {
    if (!webView.window) {
        completion(NO);
        return;
    }
    NSAlert *alert = [NSAlert new];
    alert.messageText = webView.URL.host ?: @"";
    alert.informativeText = message;
    for (NSString *title in buttons) [alert addButtonWithTitle:title];
    [self.messages addObject:alert.window];
    [alert beginSheetModalForWindow:webView.window
                  completionHandler:^(NSModalResponse response) {
                    [self.messages removeObject:alert.window];
                    completion(response == NSAlertFirstButtonReturn);
                  }];
}

- (void)webView:(WKWebView *)webView
    runJavaScriptAlertPanelWithMessage:(NSString *)message
                      initiatedByFrame:(WKFrameInfo *)frame
                     completionHandler:(void (^)(void))done {
    [self showMessage:message buttons:@[ @"好" ] from:webView completion:^(BOOL accepted) { done(); }];
}

- (void)webView:(WKWebView *)webView
    runJavaScriptConfirmPanelWithMessage:(NSString *)message
                        initiatedByFrame:(WKFrameInfo *)frame
                       completionHandler:(void (^)(BOOL))done {
    [self showMessage:message buttons:@[ @"好", @"取消" ] from:webView completion:done];
}
@end

#pragma mark - C API

#define YX_EXPORT __attribute__((visibility("default")))

/// Opens [url]. [start_script] runs at the start of every document in the main frame.
/// A [hidden] page never reaches a window: it keeps normal timers and never plays media by itself.
YX_EXPORT void yx_open(int64_t page_id, const char *url, const char *start_script, int hidden) {
    NSString *target = to_string(url), *script = to_string(start_script);
    on_main(^{
      if (!pages) pages = [NSMutableDictionary new];
      if (pages[@(page_id)]) return;
      WKWebViewConfiguration *configuration = [WKWebViewConfiguration new];
      configuration.applicationNameForUserAgent = safari_user_agent_suffix();
      if (script.length) {
          [configuration.userContentController
              addUserScript:[[WKUserScript alloc] initWithSource:script
                                                   injectionTime:WKUserScriptInjectionTimeAtDocumentStart
                                                forMainFrameOnly:YES]];
      }
      if (hidden) {
          configuration.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeAll;
          if (@available(macOS 14.0, *)) {
              configuration.preferences.inactiveSchedulingPolicy = WKInactiveSchedulingPolicyNone;
          }
      }
      YXPage *page = [YXPage new];
      page.popups = [NSMutableArray new];
      page.messages = [NSMutableArray new];
      page.view = [[YXWebView alloc] initWithFrame:NSMakeRect(0, 0, 1280, 800) configuration:configuration];
      page.view.UIDelegate = page;
      page.view.navigationDelegate = page;
      page.view.allowsBackForwardNavigationGestures = !hidden;
      pages[@(page_id)] = page;
      load_url(page.view, target);
    });
}

/// Shows the page inside [ns_window]; the frame is in points from the content area's top left.
YX_EXPORT void yx_place(int64_t page_id, void *ns_window, double x, double y, double width, double height) {
    NSWindow *window = (__bridge NSWindow *)ns_window;
    on_main(^{
      WKWebView *view = pages[@(page_id)].view;
      NSView *content = window.contentView;
      if (!view || !content) return;
      double top = content.isFlipped ? y : content.bounds.size.height - y - height;
      view.frame = NSMakeRect(x, top, width, height);
      // Stays at the same distance from the top while the window resizes, until AWT calls again.
      view.autoresizingMask = content.isFlipped ? NSViewMaxYMargin : NSViewMinYMargin;
      if (view.superview != content) [content addSubview:view positioned:NSWindowAbove relativeTo:nil];
    });
}

/// Hides or shows a placed page, so that the app can draw a dialog where it was.
YX_EXPORT void yx_set_visible(int64_t page_id, int visible) {
    on_main(^{
      WKWebView *view = pages[@(page_id)].view;
      if (!visible && view.window && !view.hidden) [view.window makeFirstResponder:view.superview];
      view.hidden = !visible;
    });
}

YX_EXPORT void yx_load(int64_t page_id, const char *url) {
    NSString *target = to_string(url);
    on_main(^{ load_url(pages[@(page_id)].view, target); });
}

YX_EXPORT void yx_reload(int64_t page_id) {
    on_main(^{ [pages[@(page_id)].view reload]; });
}

/// Runs [script] and reports the page's address with the result as text; NULL means no result.
YX_EXPORT void yx_eval(int64_t page_id, const char *script, yx_eval_callback callback, int64_t request) {
    NSString *source = to_string(script);
    on_main(^{
      WKWebView *view = pages[@(page_id)].view;
      if (!view || !source) {
          callback(request, NULL, NULL);
          return;
      }
      [view evaluateJavaScript:source
             completionHandler:^(id result, NSError *error) {
               BOOL empty = error || !result || result == NSNull.null;
               callback(request, view.URL.absoluteString.UTF8String, empty ? NULL : [result description].UTF8String);
             }];
    });
}

YX_EXPORT void yx_close(int64_t page_id) {
    on_main(^{
      YXPage *page = pages[@(page_id)];
      if (!page) return;
      [pages removeObjectForKey:@(page_id)];
      // WebKit requires an answer to every message, so they are dismissed rather than dropped.
      for (NSWindow *message in page.messages.copy) [message.sheetParent endSheet:message];
      for (NSWindow *popup in page.popups.copy) [popup close];
      NSWindow *window = page.view.window;
      if (window) [window makeFirstResponder:page.view.superview];
      [page.view stopLoading];
      page.view.UIDelegate = nil;
      page.view.navigationDelegate = nil;
      [page.view removeFromSuperview];
    });
}

/// Reports every cookie as a JSON array of {name, value, domain}, HttpOnly ones included.
YX_EXPORT void yx_cookies(yx_text_callback callback, int64_t request) {
    on_main(^{
      [WKWebsiteDataStore.defaultDataStore.httpCookieStore getAllCookies:^(NSArray<NSHTTPCookie *> *cookies) {
        NSMutableArray *list = [NSMutableArray new];
        for (NSHTTPCookie *cookie in cookies) {
            [list addObject:@{@"name": cookie.name, @"value": cookie.value, @"domain": cookie.domain}];
        }
        NSData *json = [NSJSONSerialization dataWithJSONObject:list options:0 error:nil];
        NSString *text = json ? [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding] : nil;
        callback(request, text.UTF8String);
      }];
    });
}

/// Forgets a site's cookies and stored data. [domains] is separated by newlines and covers subdomains.
YX_EXPORT void yx_clear_site_data(const char *domains, yx_text_callback callback, int64_t request) {
    NSArray<NSString *> *targets = [to_string(domains).lowercaseString componentsSeparatedByString:@"\n"];
    on_main(^{
      WKWebsiteDataStore *store = WKWebsiteDataStore.defaultDataStore;
      dispatch_group_t group = dispatch_group_create();
      dispatch_group_enter(group);
      [store.httpCookieStore getAllCookies:^(NSArray<NSHTTPCookie *> *cookies) {
        for (NSHTTPCookie *cookie in cookies) {
            NSString *domain = cookie.domain.lowercaseString;
            if ([domain hasPrefix:@"."]) domain = [domain substringFromIndex:1];
            for (NSString *target in targets) {
                if (![domain isEqualToString:target] &&
                    ![domain hasSuffix:[@"." stringByAppendingString:target]]) continue;
                dispatch_group_enter(group);
                [store.httpCookieStore deleteCookie:cookie completionHandler:^{ dispatch_group_leave(group); }];
                break;
            }
        }
        dispatch_group_leave(group);
      }];
      NSSet<NSString *> *types = WKWebsiteDataStore.allWebsiteDataTypes;
      dispatch_group_enter(group);
      [store fetchDataRecordsOfTypes:types
                   completionHandler:^(NSArray<WKWebsiteDataRecord *> *records) {
                     NSPredicate *listed = [NSPredicate predicateWithBlock:^BOOL(WKWebsiteDataRecord *record, id _) {
                       return [targets containsObject:record.displayName.lowercaseString];
                     }];
                     [store removeDataOfTypes:types
                               forDataRecords:[records filteredArrayUsingPredicate:listed]
                            completionHandler:^{ dispatch_group_leave(group); }];
                   }];
      dispatch_group_notify(group, dispatch_get_main_queue(), ^{ callback(request, ""); });
    });
}
