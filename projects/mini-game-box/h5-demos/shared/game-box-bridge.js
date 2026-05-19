/**
 * GameBox Bridge — 游戏盒子 JS Bridge 接口层
 *
 * 双层策略:
 *   1. WebView 环境: 优先调用 window.GameBoxBridge；如果 Flutter 只暴露
 *      MiniBoxBridge JavaScriptChannel，则在这里封装 Promise 请求/响应。
 *   2. 独立浏览器环境: 降级为 localStorage 模拟, 方便 H5 开发时独立调试
 *
 * 所有 H5 游戏统一通过此文件与盒子通信, 不直接操作 localStorage 或网络请求
 */

(function () {
  'use strict';

  var requestSeq = 0;
  var pendingRequests = {};

  // --- Flutter JavaScriptChannel Promise 封装 ---
  // webview_flutter 的 JavaScriptChannel 只有 postMessage，没有返回值；
  // 因此这里用 requestId 把每次调用和 Flutter 回包对应起来。
  const NativeChannelBridge = {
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

  const resolveRuntimeBridge = function () {
    if (typeof window.GameBoxBridge !== 'undefined') {
      return window.GameBoxBridge;
    }
    if (typeof window.MiniBoxBridge !== 'undefined') {
      return NativeChannelBridge;
    }
    return MockBridge;
  };

  const runtimeLabel = function () {
    if (typeof window.GameBoxBridge !== 'undefined') return 'Flutter WebView (GameBoxBridge)';
    if (typeof window.MiniBoxBridge !== 'undefined') return 'Flutter WebView (MiniBoxBridge)';
    return '独立浏览器 (Mock)';
  };

  // --- Mock 实现 (独立浏览器调试用) ---
  const MockBridge = {
    _storage: {
      get: function (key) {
        try {
          return JSON.parse(localStorage.getItem('gamebox_' + key));
        } catch (e) {
          return null;
        }
      },
      set: function (key, value) {
        localStorage.setItem('gamebox_' + key, JSON.stringify(value));
      },
    },

    /** 获取登录 Token (mock 返回固定值) */
    getToken: function () {
      return Promise.resolve('mock_token_dev_' + Date.now());
    },

    /** 读取存档 */
    loadProgress: function (gameId) {
      var data = this._storage.get('save_' + gameId);
      console.log('[MockBridge] loadProgress gameId=' + gameId, data);
      return Promise.resolve(data || null);
    },

    /** 保存存档 */
    saveProgress: function (gameId, data) {
      data._savedAt = new Date().toISOString();
      data._saveVersion = (this._storage.get('save_' + gameId) || {})._saveVersion || 0;
      data._saveVersion += 1;
      this._storage.set('save_' + gameId, data);
      console.log('[MockBridge] saveProgress gameId=' + gameId, data);
      return Promise.resolve({ success: true, version: data._saveVersion });
    },

    /** 创建内购订单 → 返回 orderNo */
    createPurchaseOrder: function (gameId, skuId) {
      var orderNo = 'MOCK_ORDER_' + Date.now() + '_' + Math.random().toString(36).slice(2, 8);
      console.log('[MockBridge] createPurchaseOrder gameId=' + gameId + ' skuId=' + skuId + ' orderNo=' + orderNo);
      return Promise.resolve(orderNo);
    },

    /** 支付订单 → 返回成功/失败 */
    pay: function (orderNo) {
      console.log('[MockBridge] pay orderNo=' + orderNo);
      // mock 流程默认稳定成功，方便本地和浏览器自测时复现完整闭环
      return Promise.resolve(true);
    },

    /** 确认发货 → 返回道具配置 */
    deliver: function (orderNo) {
      console.log('[MockBridge] deliver orderNo=' + orderNo);
      return Promise.resolve({ delivered: true, orderNo: orderNo, deliveredAt: new Date().toISOString() });
    },

    /** 获取道具库存 (mock 返回空) */
    getInventory: function (gameId) {
      var inv = this._storage.get('inventory_' + gameId) || [];
      return Promise.resolve(inv);
    },

    /** 添加到道具库存 (mock) */
    addToInventory: function (gameId, item) {
      var inv = this._storage.get('inventory_' + gameId) || [];
      inv.push(Object.assign({}, item, { obtainedAt: new Date().toISOString() }));
      this._storage.set('inventory_' + gameId, inv);
      return Promise.resolve(inv);
    },

    /** 分享到社区 (mock) */
    shareToCommunity: function (title, content, imageUrl) {
      var shares = this._storage.get('shared_posts') || [];
      var entry = {
        title: title,
        content: content,
        imageUrl: imageUrl || null,
        sharedAt: new Date().toISOString(),
      };
      shares.push(entry);
      this._storage.set('shared_posts', shares);
      console.log('[MockBridge] shareToCommunity', entry);
      return Promise.resolve(entry);
    },
  };

  // --- 统一对外接口 ---
  // 所有 H5 游戏代码中只使用 window.GameBoxBridgeAPI, 不关心底层是真是 mock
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

    /** 添加道具到库存 (mock) */
    addToInventory: function (gameId, item) {
      return resolveRuntimeBridge().addToInventory(gameId, item);
    },

    /** 分享到社区 (H5 游戏内调用, mock 模式弹出确认) */
    shareToCommunity: function (title, content, imageUrl) {
      return resolveRuntimeBridge().shareToCommunity(title, content, imageUrl);
    },
  };

  console.log('[GameBoxBridge] 已初始化, 运行环境: ' + runtimeLabel());
})();
