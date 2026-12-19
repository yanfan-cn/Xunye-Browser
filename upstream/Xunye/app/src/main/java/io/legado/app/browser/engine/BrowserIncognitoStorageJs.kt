package io.legado.app.browser.engine

/**
 * SPEC-299：无痕页面的本地存储必须是「内存版本」。
 *
 * 无痕与常规共用默认浏览器配置（SPEC-294 为避免原生崩溃）。如果直接打开网页本地存储，
 * 无痕页写入的 localStorage 会落在磁盘上、对常规页面可见；退出时统一清理又会误删常规
 * 的数据。所以无痕页在文档起始把 window.localStorage 换成一个内存实现，底层借本标签页
 * 自己的 sessionStorage 存（按标签、按站点隔离，标签关闭即丢），常规页面继续读写真实存储。
 *
 * 已知限制：IndexedDB / CacheStorage 未覆盖，仍与常规共用。
 */
object BrowserIncognitoStorageJs {

    /**
     * 必须在页面脚本之前执行（AwContents.addDocumentStartJavaScript）。
     * 脚本内不使用 `$`，避免 Kotlin 原始字符串插值。
     */
    val SCRIPT: String = """
(function () {
  try {
    if (window.__xunyeIncognitoMemoryStorage) return;
    window.__xunyeIncognitoMemoryStorage = true;
    var PREFIX = '__xunye_inc__:';
    var backing = window.sessionStorage;
    if (!backing) return;
    function keys() {
      var out = [];
      try {
        for (var i = 0; i < backing.length; i++) {
          var k = backing.key(i);
          if (k && k.indexOf(PREFIX) === 0) out.push(k.substring(PREFIX.length));
        }
      } catch (e) {}
      return out;
    }
    function read(k) {
      try { return backing.getItem(PREFIX + k); } catch (e) { return null; }
    }
    function write(k, v) {
      try { backing.setItem(PREFIX + k, String(v)); } catch (e) {}
    }
    function drop(k) {
      try { backing.removeItem(PREFIX + k); } catch (e) {}
    }
    var api = {
      getItem: function (k) { return read(String(k)); },
      setItem: function (k, v) { write(String(k), String(v)); },
      removeItem: function (k) { drop(String(k)); },
      clear: function () {
        var ks = keys();
        for (var i = 0; i < ks.length; i++) drop(ks[i]);
      },
      key: function (i) {
        var ks = keys();
        return (i >= 0 && i < ks.length) ? ks[i] : null;
      }
    };
    Object.defineProperty(api, 'length', {
      configurable: true,
      get: function () { return keys().length; }
    });
    var store = api;
    if (typeof Proxy === 'function') {
      store = new Proxy(api, {
        get: function (t, p) {
          if (p === 'length') return keys().length;
          if (typeof p === 'string' && Object.prototype.hasOwnProperty.call(t, p)) return t[p];
          if (p === Symbol.toStringTag) return 'Storage';
          if (typeof p === 'string' && p in Object.prototype && read(p) === null) return t[p];
          if (typeof p === 'string') {
            var v = read(p);
            return v === null ? undefined : v;
          }
          return undefined;
        },
        set: function (t, p, v) {
          if (typeof p === 'string' && !Object.prototype.hasOwnProperty.call(t, p)) {
            write(p, v);
            return true;
          }
          if (typeof p === 'string') write(p, v);
          return true;
        },
        deleteProperty: function (t, p) {
          if (typeof p === 'string') drop(p);
          return true;
        },
        has: function (t, p) {
          if (typeof p === 'string' && read(p) !== null) return true;
          return p in t;
        },
        ownKeys: function () { return keys(); },
        getOwnPropertyDescriptor: function (t, p) {
          if (typeof p === 'string') {
            var v = read(p);
            if (v !== null) {
              return { value: v, writable: true, enumerable: true, configurable: true };
            }
          }
          return undefined;
        }
      });
    }
    try {
      Object.defineProperty(window, 'localStorage', {
        configurable: true,
        get: function () { return store; }
      });
    } catch (e) {
      // Never assign to the underlying persistent store.
    }
  } catch (e) {}
})();
    """.trimIndent()
}
