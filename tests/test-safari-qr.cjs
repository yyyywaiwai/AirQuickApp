// Exercise the packaged content script with synthetic links and no network.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const root = path.resolve(__dirname, "../iosApp/AirQuickSafari");
const manifest = require(path.join(root, "manifest.json"));
assert.deepEqual(manifest.content_scripts[0].matches, ["https://quickshare.google/qrcode*"]);
assert.equal(manifest.permissions, undefined);
for (const lang of ["en", "ja", "zh_CN", "pl"]) {
    const messages = require(path.join(root, "_locales", lang, "messages.json"));
    for (const id of ["open", "close", "summary"]) assert.ok(messages[id].message);
}
const source = fs.readFileSync(path.join(root, manifest.content_scripts[0].js[0]), "utf8");
const site = "https://quickshare.google/qrcode";
const key = "#key=AAADaxfR8uEsQkf4vOblY6RA8ncDfYEt6zOg9KE5RdiYwpY";

function load(href, subframe = false) {
    const listeners = {};
    const window = { addEventListener: (type, fn) => listeners[type] = fn };
    window.top = subframe ? {} : window;
    const navigations = [];
    const location = { href, assign: url => navigations.push(url) };
    const banners = new Set();
    const document = {
        documentElement: { append: item => banners.add(item) },
        createElement: () => ({
            style: {}, children: [], setAttribute() {},
            attachShadow() { return { append: button => this.children.push(button) }; },
            addEventListener(name, handler) { this[name] = handler; },
            remove() { banners.delete(this); },
        }),
    };
    const browser = { i18n: { getMessage: id => id } };
    vm.runInNewContext(source, { URL, window, document, location, browser });
    return { location, listeners, banners, navigations };
}

for (const url of [
    site, site + "#key=abc", site + key + "&extra", site + "/other" + key,
    site + "?redirect=other" + key, site.replace("https:", "http:") + key,
    site.replace(".google/", ".google.invalid/") + key, site.replace("//", "//user@") + key,
]) assert.equal(load(url).banners.size, 0);
assert.equal(load(site + key, true).banners.size, 0);
for (const suffix of ["", "?r=ab-_"]) {
    const { location, listeners, banners, navigations } = load(site + suffix + key);
    assert.equal(banners.size, 1);
    const [open, close] = [...banners][0].children;
    assert.equal(open.textContent, "open");
    open.click({ isTrusted: false });
    assert.equal(navigations.length, 0);
    open.click({ isTrusted: true });
    assert.deepEqual(navigations, ["airquickapp://qrcode" + key]);
    location.href = site + "#other";
    open.click({ isTrusted: true });
    assert.equal(navigations.length, 1);
    listeners.hashchange();
    assert.equal(banners.size, 0);
    location.href = site + key;
    listeners.popstate();
    assert.equal(banners.size, 1);
    [...banners][0].children[1].click();
    assert.equal(banners.size, 0);
}
console.log("Safari QR: limited origin and path, explicit gesture, link handoff and dismissal passed");
