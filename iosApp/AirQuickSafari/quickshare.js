(() => {
    "use strict";
    if (window.top !== window) return;

    // Never put the pairing key in the DOM, storage or a network request.
    function currentKey() {
        const url = new URL(location.href);
        if (url.origin !== "https://quickshare.google" || url.username || url.password ||
            url.pathname !== "/qrcode" || (url.search && !/^\?r=[\w-]{4}$/.test(url.search))) return null;
        return /^#key=AAA[CD][\w-]{43}$/.test(url.hash) ? url.hash : null;
    }

    let banner;
    function refresh() {
        banner?.remove();
        const key = currentKey();
        if (!key) return;

        banner = document.createElement("div");
        banner.style.cssText = "all:initial;position:fixed;z-index:2147483647;inset:auto 12px max(16px,env(safe-area-inset-bottom)) 12px;display:flex;justify-content:center;gap:8px;pointer-events:none";
        const root = banner.attachShadow({ mode: "closed" });
        const button = (text, action) => {
            const item = document.createElement("button");
            item.type = "button";
            item.textContent = text;
            item.style.cssText = "pointer-events:auto;min-width:48px;min-height:48px;padding:10px 16px;border:0;border-radius:32px;background:#57598e;color:white;box-shadow:0 2px 10px #0003;font:600 16px system-ui";
            item.addEventListener("click", action);
            root.append(item);
            return item;
        };
        button(browser.i18n.getMessage("open"), event => {
            if (event.isTrusted && currentKey() === key) location.assign("airquickapp://qrcode" + key);
        });
        const close = button("×", () => banner.remove());
        close.style.background = "#e1e0fc";
        close.style.color = "#221e59";
        close.setAttribute("aria-label", browser.i18n.getMessage("close"));
        document.documentElement.append(banner);
    }

    refresh();
    window.addEventListener("hashchange", refresh);
    window.addEventListener("popstate", refresh);
})();
