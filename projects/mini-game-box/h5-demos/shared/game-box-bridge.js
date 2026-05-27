/**
 * GameBox bridge for H5 demos.
 *
 * Runtime strategy:
 * 1. Flutter WebView with `window.GameBoxBridge` exposed by JS channel.
 * 2. Flutter WebView with `window.MiniBoxBridge` exposed by JS channel.
 * 3. Plain browser mode uses direct HTTP calls to the backend.
 *
 * Browser mode is intentionally backend-backed now, so purchases and saves
 * can be persisted even outside Flutter.
 */

(function () {
  'use strict';

  var requestSeq = 0;
  var pendingRequests = {};
  var browserStoragePrefix = 'gamebox_browser_';

  function storageGet(key) {
    try {
      return window.localStorage.getItem(browserStoragePrefix + key);
    } catch (error) {
      return null;
    }
  }

  function storageSet(key, value) {
    try {
      window.localStorage.setItem(browserStoragePrefix + key, value);
    } catch (error) {
      // Ignore storage failures and keep the network flow working.
    }
  }

  function storageRemove(key) {
    try {
      window.localStorage.removeItem(browserStoragePrefix + key);
    } catch (error) {
      // Ignore storage failures.
    }
  }

  function unwrapEnvelope(payload) {
    if (payload && typeof payload === 'object' &&
        Object.prototype.hasOwnProperty.call(payload, 'data')) {
      return payload.data;
    }
    return payload;
  }

  function safeJsonParse(text) {
    if (!text) {
      return null;
    }
    return JSON.parse(text);
  }

  function parseSavePayload(payload) {
    if (payload == null) {
      return null;
    }
    if (typeof payload !== 'string') {
      return payload;
    }
    try {
      return JSON.parse(payload);
    } catch (error) {
      return payload;
    }
  }

  function buildBridgeError(payload, statusCode) {
    var error = payload && typeof payload === 'object' ? payload.error : null;
    if (error && typeof error === 'object') {
      return {
        code: error.code ? String(error.code) : 'BRIDGE_CALL_FAILED',
        message: error.message ? String(error.message) : 'Request to backend failed',
        retryable: error.retryable === true,
        status: statusCode,
        latest: payload.latest || null,
      };
    }

    return {
      code: 'HTTP_' + statusCode,
      message: 'Request to backend failed',
      retryable: statusCode >= 500,
      status: statusCode,
    };
  }

  function resolveApiBaseUrl() {
    var explicit = null;
    try {
      explicit = new URLSearchParams(window.location.search).get('apiBaseUrl');
    } catch (error) {
      explicit = null;
    }
    if (explicit) {
      return explicit.replace(/\/$/, '');
    }

    var storedBase = storageGet('api_base_url');
    if (storedBase) {
      return storedBase.replace(/\/$/, '');
    }

    if (window.GameBoxApiBaseUrl) {
      return String(window.GameBoxApiBaseUrl).replace(/\/$/, '');
    }

    if (
      window.location &&
      /^https?:$/.test(window.location.protocol) &&
      window.location.origin &&
      window.location.origin !== 'null'
    ) {
      return window.location.origin.replace(/\/$/, '');
    }

    return 'http://127.0.0.1:8080';
  }

  function resolveManifestUrl(gameId, explicitManifestUrl) {
    if (explicitManifestUrl) {
      return explicitManifestUrl;
    }

    return resolveApiBaseUrl() + '/api/files/games/' + encodeURIComponent(String(gameId || 1)) + '/manifest';
  }

  function requestJson(method, path, body, options) {
    var normalizedOptions = options || {};
    var requiresAuth = normalizedOptions.auth !== false;
    var retryOnUnauthorized = normalizedOptions.retryOnUnauthorized !== false;

    function sendOnce() {
      var headers = {
        'Content-Type': 'application/json',
      };

      if (requiresAuth) {
        var token = storageGet('auth_token');
        if (token) {
          headers.Authorization = 'Bearer ' + token;
        }
      }

      var requestInit = {
        method: method,
        headers: headers,
        credentials: 'omit',
      };

      if (body !== undefined && body !== null && method.toUpperCase() !== 'GET') {
        requestInit.body = typeof body === 'string' ? body : JSON.stringify(body);
      }

      return fetch(resolveApiBaseUrl() + path, requestInit).then(function (response) {
        return response.text().then(function (text) {
          var payload = null;
          if (text) {
            payload = safeJsonParse(text);
          }
          if (!response.ok) {
            throw buildBridgeError(payload, response.status);
          }
          return payload;
        }).catch(function (parseError) {
          if (!response.ok) {
            throw buildBridgeError(null, response.status);
          }
          throw parseError;
        });
      });
    }

    return sendOnce().catch(function (error) {
      if (requiresAuth && retryOnUnauthorized && error && error.status === 401) {
        storageRemove('auth_token');
        return getToken().then(function () {
          return requestJson(method, path, body, {
            auth: requiresAuth,
            retryOnUnauthorized: false,
          });
        });
      }
      throw error;
    });
  }

  function getToken() {
    var cachedToken = storageGet('auth_token');
    if (cachedToken) {
      return Promise.resolve(cachedToken);
    }

    return requestJson('POST', '/api/auth/login', {
      username: 'demo',
      password: '123456',
    }, {
      auth: false,
      retryOnUnauthorized: false,
    }).then(function (payload) {
      var login = unwrapEnvelope(payload) || {};
      var token = login.token || '';
      if (!token) {
        throw {
          code: 'AUTH_TOKEN_MISSING',
          message: 'Backend login did not return a token',
          retryable: false,
        };
      }
      storageSet('auth_token', token);
      return token;
    });
  }

  function loadBrowserProgress(gameId) {
    return Promise.all([
      requestJson('GET', '/api/profile/me', null, {
        auth: true,
        retryOnUnauthorized: true,
      }),
      requestJson('GET', '/api/saves/' + encodeURIComponent(gameId), null, {
        auth: true,
        retryOnUnauthorized: true,
      }),
    ]).then(function (results) {
      var profile = unwrapEnvelope(results[0]) || {};
      var snapshot = unwrapEnvelope(results[1]);
      var walletBalance = profile.walletBalanceFen || 0;

      if (!snapshot || !snapshot.payload) {
        return {
          walletBalance: walletBalance,
          inventory: [],
          lastOrderNo: '',
          paymentState: '暂无云存档',
          saveVersion: 0,
        };
      }

      var payload = parseSavePayload(snapshot.payload);
      if (payload && typeof payload === 'object') {
        if (typeof payload.walletBalance === 'undefined') {
          payload.walletBalance = walletBalance;
        }
        if (typeof payload.inventory === 'undefined') {
          payload.inventory = [];
        }
        if (typeof payload.lastOrderNo === 'undefined') {
          payload.lastOrderNo = '';
        }
        if (typeof payload.paymentState === 'undefined') {
          payload.paymentState = '已读取云存档';
        }
        payload.saveVersion = snapshot.saveVersion || payload.saveVersion || 0;
        return payload;
      }

      return {
        walletBalance: walletBalance,
        inventory: [],
        lastOrderNo: '',
        paymentState: '已读取云存档',
        saveVersion: snapshot.saveVersion || 0,
      };
    }).catch(function (error) {
      if (error && error.status === 404) {
        return {
          walletBalance: 0,
          inventory: [],
          lastOrderNo: '',
          paymentState: '暂无云存档',
          saveVersion: 0,
        };
      }
      throw error;
    });
  }

  function saveBrowserProgress(gameId, data) {
    var payload = typeof data === 'string' ? data : JSON.stringify(data || {});
    var nextVersion = 1;

    return requestJson('GET', '/api/saves/' + encodeURIComponent(gameId), null, {
      auth: true,
      retryOnUnauthorized: true,
    }).then(function (response) {
      var existing = unwrapEnvelope(response);
      if (existing && existing.saveVersion) {
        nextVersion = Number(existing.saveVersion) + 1;
      }

      return requestJson('POST', '/api/saves/' + encodeURIComponent(gameId), {
        saveVersion: nextVersion,
        deviceId: storageGet('device_id') || ('browser-' + Date.now()),
        payload: payload,
      }, {
        auth: true,
        retryOnUnauthorized: true,
      });
    }).then(function (response) {
      var saved = unwrapEnvelope(response) || {};
      return {
        success: true,
        version: saved.saveVersion || nextVersion,
      };
    });
  }

  function browserInventoryKey(gameId) {
    return 'inventory_' + gameId;
  }

  function readJsonList(key) {
    try {
      return JSON.parse(storageGet(key) || '[]');
    } catch (error) {
      return [];
    }
  }

  function writeJsonList(key, value) {
    storageSet(key, JSON.stringify(value));
  }

  var NativeChannelBridge = {
    call: function (method, args) {
      return new Promise(function (resolve, reject) {
        if (!window.MiniBoxBridge || typeof window.MiniBoxBridge.postMessage !== 'function') {
          reject({ code: 'BRIDGE_NOT_READY', message: 'MiniBoxBridge is not ready', retryable: true });
          return;
        }

        var requestId = 'bridge_' + Date.now() + '_' + (++requestSeq);
        var timer = setTimeout(function () {
          delete pendingRequests[requestId];
          reject({ code: 'BRIDGE_TIMEOUT', message: method + ' timed out', retryable: true });
        }, 15000);

        pendingRequests[requestId] = {
          resolve: resolve,
          reject: reject,
          timer: timer,
        };

        window.MiniBoxBridge.postMessage(JSON.stringify({
          requestId: requestId,
          method: method,
          args: args || [],
        }));
      });
    },

    getToken: function () {
      return this.call('getToken', []);
    },

    loadProgress: function (gameId) {
      return this.call('loadProgress', [gameId]);
    },

    saveProgress: function (gameId, data) {
      return this.call('saveProgress', [gameId, data]);
    },

    createPurchaseOrder: function (gameId, skuId) {
      return this.call('createPurchaseOrder', [gameId, skuId]);
    },

    pay: function (orderNo) {
      return this.call('pay', [orderNo]);
    },

    deliver: function (orderNo) {
      return this.call('deliver', [orderNo]);
    },

    getInventory: function (gameId) {
      return this.call('getInventory', [gameId]);
    },

    addToInventory: function (gameId, item) {
      return this.call('addToInventory', [gameId, item]);
    },

    shareToCommunity: function (title, content, imageUrl) {
      return this.call('shareToCommunity', [title, content, imageUrl]);
    },
  };

  window.GameBoxBridgeNativeComplete = function (payload) {
    var message = typeof payload === 'string' ? JSON.parse(payload) : payload;
    var pending = pendingRequests[message.requestId];
    if (!pending) {
      return;
    }

    clearTimeout(pending.timer);
    delete pendingRequests[message.requestId];

    if (message.success) {
      pending.resolve(message.data);
    } else {
      pending.reject(message.error || { code: 'BRIDGE_ERROR', message: 'Bridge call failed', retryable: true });
    }
  };

  var BrowserHttpBridge = {
    getToken: function () {
      return getToken();
    },

    loadProgress: function (gameId) {
      return loadBrowserProgress(gameId);
    },

    saveProgress: function (gameId, data) {
      return saveBrowserProgress(gameId, data);
    },

    createPurchaseOrder: function (gameId, skuId) {
      return requestJson('POST', '/api/iap/order', {
        gameId: gameId,
        skuId: skuId,
      }, {
        auth: true,
        retryOnUnauthorized: true,
      }).then(function (response) {
        var order = unwrapEnvelope(response) || {};
        if (!order.orderNo) {
          throw {
            code: 'ORDER_RESPONSE_INVALID',
            message: 'Backend did not return an order number',
            retryable: false,
          };
        }
        return order.orderNo;
      });
    },

    pay: function (orderNo) {
      return requestJson('POST', '/api/iap/order/' + encodeURIComponent(orderNo) + '/pay', null, {
        auth: true,
        retryOnUnauthorized: true,
      }).then(function (response) {
        var order = unwrapEnvelope(response) || {};
        return order.status === 'PAID';
      });
    },

    deliver: function (orderNo) {
      return Promise.resolve({
        delivered: true,
        orderNo: orderNo,
        deliveredAt: new Date().toISOString(),
      });
    },

    getInventory: function (gameId) {
      return Promise.resolve(readJsonList(browserInventoryKey(gameId)));
    },

    addToInventory: function (gameId, item) {
      var inventory = readJsonList(browserInventoryKey(gameId));
      inventory.push(Object.assign({}, item, { obtainedAt: new Date().toISOString() }));
      writeJsonList(browserInventoryKey(gameId), inventory);
      return Promise.resolve(inventory);
    },

    shareToCommunity: function (title, content, imageUrl) {
      var shares = readJsonList('shared_posts');
      var entry = {
        title: title,
        content: content,
        imageUrl: imageUrl || null,
        sharedAt: new Date().toISOString(),
      };
      shares.push(entry);
      writeJsonList('shared_posts', shares);
      return Promise.resolve(entry);
    },
  };

  function resolveRuntimeBridge() {
    if (typeof window.GameBoxBridge !== 'undefined') {
      return window.GameBoxBridge;
    }
    if (typeof window.MiniBoxBridge !== 'undefined') {
      return NativeChannelBridge;
    }
    return BrowserHttpBridge;
  }

  function runtimeLabel() {
    if (typeof window.GameBoxBridge !== 'undefined') return 'Flutter WebView (GameBoxBridge)';
    if (typeof window.MiniBoxBridge !== 'undefined') return 'Flutter WebView (MiniBoxBridge)';
    return 'Browser HTTP backend bridge';
  }

  window.GameBoxBridgeHelpers = {
    resolveApiBaseUrl: resolveApiBaseUrl,
    resolveManifestUrl: resolveManifestUrl,
    runtimeLabel: runtimeLabel,
  };

  window.GameBoxBridgeAPI = {
    getToken: function () {
      return resolveRuntimeBridge().getToken();
    },

    loadProgress: function (gameId) {
      return resolveRuntimeBridge().loadProgress(gameId);
    },

    saveProgress: function (gameId, data) {
      return resolveRuntimeBridge().saveProgress(gameId, data);
    },

    createPurchaseOrder: function (gameId, skuId) {
      return resolveRuntimeBridge().createPurchaseOrder(gameId, skuId);
    },

    pay: function (orderNo) {
      return resolveRuntimeBridge().pay(orderNo);
    },

    deliver: function (orderNo) {
      return resolveRuntimeBridge().deliver(orderNo);
    },

    getInventory: function (gameId) {
      return resolveRuntimeBridge().getInventory(gameId);
    },

    addToInventory: function (gameId, item) {
      return resolveRuntimeBridge().addToInventory(gameId, item);
    },

    shareToCommunity: function (title, content, imageUrl) {
      return resolveRuntimeBridge().shareToCommunity(title, content, imageUrl);
    },
  };

  console.log('[GameBoxBridge] initialized, runtime: ' + runtimeLabel());
})();
