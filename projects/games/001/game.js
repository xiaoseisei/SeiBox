(function () {
  'use strict';

  const CONFIG = {
    gameId: 1,
    saveKey: 'seibox_mmo_lite_001_save_v1',
    worldWidth: 3200,
    worldHeight: 2200,
    tileSize: 80,
    playerRadius: 18,
    playerSpeed: 280,
    dashSpeed: 700,
    dashDuration: 0.16,
    attackRange: 84,
    attackCooldown: 0.42,
    attackDamageBase: 12,
    skillCooldown: 6,
    skillDamageBase: 28,
    maxInventorySlots: 12,
    autosaveInterval: 12_000,
  };

  const COLORS = {
    text: '#edf7ee',
    textSoft: 'rgba(237, 247, 238, 0.72)',
    green: '#79ca72',
    greenStrong: '#58b95d',
    gold: '#f0c16b',
    blue: '#6fcbff',
    red: '#ff8181',
    shadow: 'rgba(0, 0, 0, 0.34)',
  };

  const NPCS = [
    {
      id: 'harbor',
      name: '海务长',
      short: '港口委托',
      x: 490,
      y: 590,
      zone: 'city',
      color: '#8de38b',
    },
    {
      id: 'scholar',
      name: '遗迹学者',
      short: '遗迹研究',
      x: 2500,
      y: 1500,
      zone: 'ruin',
      color: '#ffd77a',
    },
    {
      id: 'vendor',
      name: '补给员',
      short: '药剂补给',
      x: 820,
      y: 520,
      zone: 'city',
      color: '#7cc8ff',
    },
  ];

  const REMOTE_NAME_POOL = [
    'Aster',
    'Mira',
    'Kite',
    'Luna',
    'Nova',
    'Echo',
    'Rune',
    'Pico',
  ];

  const CHAT_LINES = [
    '在港口蹲任务，先把碎片刷够。',
    '浅滩这边的史莱姆会掉药剂。',
    '组队的人可以先在主城集合。',
    '我刚刚拿到了一把新武器。',
    '去遗迹前记得把血补满。',
    '这游戏的聊天频道还挺热闹。',
    '今晚先把主线任务清掉。',
  ];

  const TONE = {
    neutral: 'neutral',
    good: 'good',
    warn: 'warn',
    bad: 'bad',
  };

  function clamp(value, min, max) {
    return Math.max(min, Math.min(max, value));
  }

  function lerp(a, b, t) {
    return a + (b - a) * t;
  }

  function distance(ax, ay, bx, by) {
    return Math.hypot(bx - ax, by - ay);
  }

  function normalize(dx, dy) {
    const len = Math.hypot(dx, dy) || 1;
    return { x: dx / len, y: dy / len };
  }

  function nowIso() {
    return new Date().toLocaleTimeString([], {
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
    });
  }

  function formatInt(value) {
    return Number.isFinite(value) ? Math.floor(value).toString() : '0';
  }

  function safeJsonParse(text, fallback = null) {
    try {
      return JSON.parse(text);
    } catch (error) {
      return fallback;
    }
  }

  function makeId(prefix) {
    return `${prefix}_${Math.random().toString(36).slice(2, 10)}_${Date.now().toString(36)}`;
  }

  function seededNoise(x, y, seed = 0) {
    const value = Math.sin(x * 12.9898 + y * 78.233 + seed * 37.719) * 43758.5453;
    return value - Math.floor(value);
  }

  class BridgeClient {
    constructor(gameId, saveKey) {
      this.gameId = gameId;
      this.saveKey = saveKey;
      this.pending = new Map();
      this.timeoutMs = 4500;
      this.channel = window.MiniBoxBridge || window.GameBoxBridge || null;
      this._installCompleteHandler();
    }

    get available() {
      return Boolean(this.channel && typeof this.channel.postMessage === 'function');
    }

    _installCompleteHandler() {
      const previous = window.GameBoxBridgeNativeComplete;
      window.GameBoxBridgeNativeComplete = (payload) => {
        if (typeof previous === 'function') {
          previous(payload);
        }
        this._handleComplete(payload);
      };
    }

    _handleComplete(payload) {
      const data = typeof payload === 'string' ? safeJsonParse(payload, null) : payload;
      if (!data || typeof data !== 'object') return;
      const entry = this.pending.get(data.requestId);
      if (!entry) return;
      this.pending.delete(data.requestId);
      clearTimeout(entry.timeoutId);

      if (data.success) {
        entry.resolve(data.data);
        return;
      }

      entry.reject(data.error || { code: 'BRIDGE_ERROR', message: 'Bridge request failed' });
    }

    request(method, args = []) {
      if (!this.available) {
        return Promise.reject(new Error('bridge unavailable'));
      }

      const requestId = makeId('bridge');
      return new Promise((resolve, reject) => {
        const timeoutId = window.setTimeout(() => {
          this.pending.delete(requestId);
          reject(new Error(`bridge request timeout: ${method}`));
        }, this.timeoutMs);

        this.pending.set(requestId, { resolve, reject, timeoutId });
        this.channel.postMessage(
          JSON.stringify({
            requestId,
            method,
            args,
          }),
        );
      });
    }

    async loadProgress() {
      if (this.available) {
        try {
          return await this.request('loadProgress', [this.gameId]);
        } catch (error) {
          // Bridge unavailable or not configured; fall through to local storage.
        }
      }
      const raw = window.localStorage.getItem(this.saveKey);
      return raw ? safeJsonParse(raw, null) : null;
    }

    async saveProgress(snapshot) {
      if (this.available) {
        try {
          await this.request('saveProgress', [this.gameId, snapshot]);
          return true;
        } catch (error) {
          // Bridge unavailable or rejected, fall through to local storage.
        }
      }
      window.localStorage.setItem(this.saveKey, JSON.stringify(snapshot));
      return false;
    }
  }

  class GameApp {
    constructor() {
      this.canvas = document.getElementById('gameCanvas');
      this.ctx = this.canvas.getContext('2d');
      this.toastLayer = document.getElementById('toastLayer');

      this.worldModeLabel = document.getElementById('worldModeLabel');
      this.questCompactLabel = document.getElementById('questCompactLabel');
      this.remoteCountLabel = document.getElementById('remoteCountLabel');
      this.questStateChip = document.getElementById('questStateChip');
      this.questTitle = document.getElementById('questTitle');
      this.questDescription = document.getElementById('questDescription');
      this.objectiveList = document.getElementById('objectiveList');
      this.inventoryGrid = document.getElementById('inventoryGrid');
      this.chatLog = document.getElementById('chatLog');
      this.chatInput = document.getElementById('chatInput');
      this.chatForm = document.getElementById('chatForm');
      this.remoteList = document.getElementById('remoteList');
      this.hpText = document.getElementById('hpText');
      this.expText = document.getElementById('expText');
      this.goldText = document.getElementById('goldText');
      this.shardText = document.getElementById('shardText');
      this.atkText = document.getElementById('atkText');
      this.netText = document.getElementById('netText');
      this.hpBar = document.getElementById('hpBar');
      this.expBar = document.getElementById('expBar');
      this.locationPill = document.getElementById('locationPill');
      this.hintPill = document.getElementById('hintPill');
      this.currentGoalLabel = document.getElementById('currentGoalLabel');
      this.nearbyLabel = document.getElementById('nearbyLabel');
      this.toastLine = document.getElementById('toastLine');
      this.zonePointer = document.getElementById('zonePointer');
      this.worldModeLabel = document.getElementById('worldModeLabel');
      this.chatModeLabel = document.getElementById('chatModeLabel');
      this.inventoryCountLabel = document.getElementById('inventoryCountLabel');

      this.btnQuestGuide = document.getElementById('btnQuestGuide');
      this.btnSaveNow = document.getElementById('btnSaveNow');
      this.btnResetRun = document.getElementById('btnResetRun');
      this.btnInteractNpc = document.getElementById('btnInteractNpc');
      this.btnAttack = document.getElementById('btnAttack');
      this.btnSkill = document.getElementById('btnSkill');
      this.btnInteract = document.getElementById('btnInteract');
      this.btnAttackMobile = document.getElementById('btnAttackMobile');
      this.btnSkillMobile = document.getElementById('btnSkillMobile');
      this.btnInteractMobile = document.getElementById('btnInteractMobile');
      this.btnUsePotion = document.getElementById('btnUsePotion');
      this.btnUsePotionDock = document.getElementById('btnUsePotionDock');
      this.joystickBase = document.getElementById('joystickBase');
      this.joystickKnob = document.getElementById('joystickKnob');

      this.bridge = new BridgeClient(CONFIG.gameId, CONFIG.saveKey);
      this.running = false;
      this.lastTime = 0;
      this.resizeRaf = 0;
      this.saveTimer = 0;
      this.savePending = false;
      this.uiDirty = true;
      this.fullUiDirty = true;
      this.chatDirty = true;
      this.inventoryDirty = true;
      this.remoteDirty = true;
      this.questDirty = true;
      this.frameCounter = 0;
      this.camera = { x: 0, y: 0 };
      this.keys = new Set();
      this.hold = {
        up: false,
        down: false,
        left: false,
        right: false,
      };
      this.moveVector = { x: 0, y: 0 };
      this.joystick = {
        active: false,
        pointerId: null,
      };
      this.player = this._createDefaultPlayer();
      this.quests = this._createDefaultQuests();
      this.currentQuestIndex = 0;
      this.enemies = [];
      this.pickups = [];
      this.effects = [];
      this.projectiles = [];
      this.decorations = this._createDecorations();
      this.obstacles = this._createObstacles();
      this.remotes = this._createRemotePlayers();
      this.npcs = this._createNpcs();
      this.chatMessages = [];
      this.inventory = new Map([
        [
          'potion',
          {
            id: 'potion',
            name: '治疗药剂',
            icon: '🧪',
            qty: 1,
            type: 'consumable',
          },
        ],
      ]);
      this._syncInventoryCounters();
      this.currentZone = 'city';
      this.nearbyTarget = null;
      this.lastFightToastAt = 0;
      this.bossSpawned = false;
      this.heartbeat = 0;
      this.mobileInputVisible = window.matchMedia('(max-width: 820px)').matches;

      this._bindEvents();
      this._bindActionButtons();
      this._bootstrap().catch((error) => {
        this.toast(`初始化失败：${error.message || error}`, TONE.bad);
      });
    }

    _createDefaultPlayer() {
      return {
        name: '旅人·001',
        x: 560,
        y: 560,
        vx: 0,
        vy: 0,
        facingX: 1,
        facingY: 0,
        radius: CONFIG.playerRadius,
        level: 1,
        exp: 0,
        maxExp: 100,
        hp: 100,
        maxHp: 100,
        gold: 0,
        attack: 12,
        shards: 0,
        potions: 1,
        attackCooldown: 0,
        skillCooldown: 0,
        dashRemaining: 0,
        dashX: 0,
        dashY: 0,
        zone: 'city',
      };
    }

    _createDefaultQuests() {
      return [
        {
          id: 'harbor-cleanup',
          title: '港口清理',
          description: '在浅滩击败星沫史莱姆，收集 3 枚星尘碎片，再回到海务长处交付。',
          status: 'available',
          target: 3,
          rewardExp: 85,
          rewardGold: 40,
        },
        {
          id: 'ruin-echo',
          title: '遗迹回声',
          description: '前往遗迹击败裂隙花蕾，再与遗迹学者对话完成调查。',
          status: 'locked',
          target: 1,
          rewardExp: 160,
          rewardGold: 80,
        },
      ];
    }

    _createNpcs() {
      return NPCS.map((npc) => ({
        ...npc,
        dialogTimer: 0,
        pulse: Math.random() * Math.PI * 2,
      }));
    }

    _createDecorations() {
      const decorations = [];
      const seeds = [
        { zone: 'city', count: 24, ox: 0.18, oy: 0.22, w: 0.34, h: 0.28 },
        { zone: 'field', count: 40, ox: 0.36, oy: 0.28, w: 0.4, h: 0.32 },
        { zone: 'ruin', count: 28, ox: 0.72, oy: 0.25, w: 0.22, h: 0.34 },
      ];

      seeds.forEach((seed, seedIndex) => {
        for (let i = 0; i < seed.count; i += 1) {
          const rx = seededNoise(i + seedIndex * 10, seedIndex * 2 + 1, 99 + seedIndex);
          const ry = seededNoise(i + seedIndex * 13, seedIndex * 2 + 7, 141 + seedIndex);
          decorations.push({
            zone: seed.zone,
            x: Math.floor(CONFIG.worldWidth * (seed.ox + rx * seed.w)),
            y: Math.floor(CONFIG.worldHeight * (seed.oy + ry * seed.h)),
            kind: ['tree', 'stone', 'flower', 'lamp'][i % 4],
            seed: rx * ry,
          });
        }
      });

      return decorations;
    }

    _createObstacles() {
      return [
        { x: 300, y: 360, w: 180, h: 130, type: 'house' },
        { x: 650, y: 420, w: 220, h: 90, type: 'dock' },
        { x: 1080, y: 980, w: 240, h: 90, type: 'road-block' },
        { x: 1780, y: 820, w: 170, h: 120, type: 'stone' },
        { x: 2260, y: 1280, w: 240, h: 100, type: 'ruin-wall' },
        { x: 2550, y: 1320, w: 150, h: 220, type: 'ruin-wall' },
        { x: 2700, y: 1480, w: 160, h: 130, type: 'ruin-wall' },
      ];
    }

    _createRemotePlayers() {
      const list = [];
      for (let i = 0; i < 4; i += 1) {
        const name = REMOTE_NAME_POOL[i];
        list.push({
          id: `remote-${i}`,
          name,
          x: 720 + i * 110,
          y: 500 + (i % 2) * 86,
          targetX: 700 + i * 120,
          targetY: 500 + (i % 2) * 70,
          speed: 190 + i * 18,
          color: ['#7edc76', '#7acaff', '#ffd779', '#c57aff'][i],
          emote: '闲逛',
          emoteTimer: 4 + i,
          chatTimer: 1 + i * 1.4,
          zone: 'city',
          pulse: Math.random() * Math.PI * 2,
        });
      }
      return list;
    }

    async _bootstrap() {
      this._setModeText();
      await this._hydrate();
      this._spawnInitialEnemies();
      this._pushSystemMessage('欢迎来到星港旅团。先去港口与海务长交谈。');
      this._pushChat('系统', '欢迎来到星港旅团。先去港口与海务长交谈。', TONE.good);
      this._fitCanvas();
      window.addEventListener('resize', () => this._fitCanvas());
      requestAnimationFrame((time) => this._loop(time));
      this.running = true;
    }

    _setModeText() {
      if (this.bridge.available) {
        this.worldModeLabel.textContent = '桥接可用';
        this.chatModeLabel.textContent = '本地 + 云桥接';
        this.netText.textContent = '云桥接';
      } else {
        this.worldModeLabel.textContent = '本地模拟';
        this.chatModeLabel.textContent = '本地聊天';
        this.netText.textContent = '本地模拟';
      }
    }

    async _hydrate() {
      const snapshot = await this.bridge.loadProgress();
      if (!snapshot || typeof snapshot !== 'object') {
        this._syncUiDirtyAll();
        return;
      }

      const player = snapshot.player || {};
      this.player = {
        ...this.player,
        ...player,
        x: typeof player.x === 'number' ? player.x : this.player.x,
        y: typeof player.y === 'number' ? player.y : this.player.y,
      };

      if (snapshot.quests && Array.isArray(snapshot.quests)) {
        this.quests = this._createDefaultQuests().map((quest, index) => ({
          ...quest,
          ...snapshot.quests[index],
        }));
      }

      if (snapshot.inventory && typeof snapshot.inventory === 'object') {
        this._restoreInventory(snapshot.inventory);
      }

      if (Array.isArray(snapshot.chatMessages) && snapshot.chatMessages.length > 0) {
        this.chatMessages = snapshot.chatMessages.slice(-18);
      }

      if (Array.isArray(snapshot.remotes) && snapshot.remotes.length > 0) {
        this._restoreRemotes(snapshot.remotes);
      }

      this.currentQuestIndex = snapshot.currentQuestIndex || 0;
      this.currentZone = snapshot.currentZone || this.currentZone;
      this.bossSpawned = Boolean(snapshot.bossSpawned);
      this._syncUiDirtyAll();
    }

    _restoreInventory(snapshot) {
      const entries = Object.entries(snapshot);
      const mapping = new Map();
      entries.forEach(([key, value]) => {
        const item = value || {};
        mapping.set(key, {
          id: key,
          name: item.name || key,
          icon: item.icon || '•',
          qty: Number(item.qty) || 0,
          type: item.type || 'item',
        });
      });
      this.inventory = mapping;
      this._syncInventoryCounters();
    }

    _restoreRemotes(snapshot) {
      this.remotes = snapshot.map((remote, index) => ({
        ...this._createRemotePlayers()[index % this._createRemotePlayers().length],
        ...remote,
      }));
    }

    _spawnInitialEnemies() {
      this.enemies.length = 0;
      const slimePositions = [
        [1180, 940],
        [1300, 1080],
        [1400, 860],
        [1660, 1140],
        [1880, 980],
        [2040, 1310],
      ];

      slimePositions.forEach(([x, y], index) => {
        this.enemies.push(this._createEnemy('slime', x, y, index));
      });

      if (this.quests[0].status === 'completed') {
        this._spawnBoss();
      }
    }

    _createEnemy(type, x, y, seed = 0) {
      if (type === 'boss') {
        return {
          id: `boss-${seed}`,
          type,
          name: '裂隙花蕾',
          x,
          y,
          vx: 0,
          vy: 0,
          radius: 34,
          hp: 220,
          maxHp: 220,
          speed: 112,
          damage: 16,
          attackCooldown: 0.8,
          attackTimer: 0.4,
          respawnAt: null,
          alive: true,
          pulse: Math.random() * Math.PI * 2,
        };
      }

      return {
        id: `slime-${seed}`,
        type,
        name: '星沫史莱姆',
        x,
        y,
        vx: 0,
        vy: 0,
        radius: 20,
        hp: 42,
        maxHp: 42,
        speed: 96 + (seed % 3) * 8,
        damage: 8,
        attackCooldown: 1.2,
        attackTimer: 0.3 + (seed % 2) * 0.2,
        respawnAt: null,
        alive: true,
        wanderTimer: 0,
        targetX: x,
        targetY: y,
        pulse: Math.random() * Math.PI * 2,
      };
    }

    _spawnBoss() {
      if (this.bossSpawned) return;
      const boss = this._createEnemy('boss', 2540, 1520, 999);
      this.enemies.push(boss);
      this.bossSpawned = true;
      this._pushSystemMessage('遗迹深处出现了裂隙花蕾。');
      this.toast('新的 Boss 已出现：裂隙花蕾', TONE.warn);
    }

    _syncUiDirtyAll() {
      this.uiDirty = true;
      this.fullUiDirty = true;
      this.chatDirty = true;
      this.inventoryDirty = true;
      this.remoteDirty = true;
      this.questDirty = true;
    }

    _bindEvents() {
      window.addEventListener('keydown', (event) => this._onKeyDown(event));
      window.addEventListener('keyup', (event) => this._onKeyUp(event));
      document.addEventListener('visibilitychange', () => {
        if (document.hidden) {
          this._scheduleSave('hidden');
        }
      });

      this.chatForm.addEventListener('submit', (event) => {
        event.preventDefault();
        this._sendChatFromInput();
      });

      this.btnQuestGuide.addEventListener('click', () => {
        this.toast('先与海务长交谈，接取港口清理委托。', TONE.good);
      });

      this.btnSaveNow.addEventListener('click', () => {
        this._scheduleSave('manual');
        this.toast('已请求保存进度。', TONE.good);
      });

      this.btnResetRun.addEventListener('click', () => {
        this._hardReset();
      });

      this.btnInteractNpc.addEventListener('click', () => this._handleInteract());
      this.btnAttack.addEventListener('click', () => this._handleAttack());
      this.btnSkill.addEventListener('click', () => this._handleSkill());
      this.btnInteract.addEventListener('click', () => this._handleInteract());
      this.btnAttackMobile.addEventListener('click', () => this._handleAttack());
      this.btnSkillMobile.addEventListener('click', () => this._handleSkill());
      this.btnInteractMobile.addEventListener('click', () => this._handleInteract());
      this.btnUsePotion.addEventListener('click', () => this._usePotion());
      if (this.btnUsePotionDock) {
        this.btnUsePotionDock.addEventListener('click', () => this._usePotion());
      }

      document.querySelectorAll('[data-hold]').forEach((button) => {
        const holdKey = button.getAttribute('data-hold');
        const setHold = (value) => {
          this.hold[holdKey] = value;
          button.classList.toggle('is-holding', value);
        };
        const stopHold = () => setHold(false);

        button.addEventListener('pointerdown', (event) => {
          event.preventDefault();
          setHold(true);
          button.setPointerCapture(event.pointerId);
        });
        button.addEventListener('pointerup', stopHold);
        button.addEventListener('pointercancel', stopHold);
        button.addEventListener('lostpointercapture', stopHold);
      });

      this._bindJoystick();
    }

    _bindActionButtons() {
      // No-op helper kept for readability if the controls expand later.
    }

    _bindJoystick() {
      if (!this.joystickBase || !this.joystickKnob) return;

      const stopJoystick = () => {
        this.joystick.active = false;
        this.joystick.pointerId = null;
        this.moveVector.x = 0;
        this.moveVector.y = 0;
        this._syncJoystickKnob();
      };

      const updateFromPointer = (clientX, clientY) => {
        const rect = this.joystickBase.getBoundingClientRect();
        const centerX = rect.left + rect.width / 2;
        const centerY = rect.top + rect.height / 2;
        const maxRadius = Math.max(32, rect.width * 0.5 - 24);
        const dx = clientX - centerX;
        const dy = clientY - centerY;
        const distanceToCenter = Math.hypot(dx, dy);
        if (distanceToCenter <= 0.0001) {
          this.moveVector.x = 0;
          this.moveVector.y = 0;
          this._syncJoystickKnob();
          return;
        }

        const clampedDistance = Math.min(distanceToCenter, maxRadius);
        const scale = clampedDistance / maxRadius;
        const nx = (dx / distanceToCenter) * scale;
        const ny = (dy / distanceToCenter) * scale;
        this.moveVector.x = nx;
        this.moveVector.y = ny;
        this._syncJoystickKnob();
      };

      this.joystickBase.addEventListener('pointerdown', (event) => {
        if (event.pointerType === 'mouse' && event.button !== 0) return;
        event.preventDefault();
        this.joystick.active = true;
        this.joystick.pointerId = event.pointerId;
        this.joystickBase.setPointerCapture(event.pointerId);
        updateFromPointer(event.clientX, event.clientY);
      });

      this.joystickBase.addEventListener('pointermove', (event) => {
        if (!this.joystick.active || event.pointerId !== this.joystick.pointerId) return;
        event.preventDefault();
        updateFromPointer(event.clientX, event.clientY);
      });

      this.joystickBase.addEventListener('pointerup', stopJoystick);
      this.joystickBase.addEventListener('pointercancel', stopJoystick);
      this.joystickBase.addEventListener('lostpointercapture', stopJoystick);
      this._syncJoystickKnob();
    }

    _syncJoystickKnob() {
      if (!this.joystickKnob) return;
      const rect = this.joystickBase ? this.joystickBase.getBoundingClientRect() : null;
      const range = rect ? Math.max(32, rect.width * 0.5 - 24) : 64;
      const offsetX = this.moveVector.x * range;
      const offsetY = this.moveVector.y * range;
      this.joystickKnob.style.transform = `translate(-50%, -50%) translate(${offsetX}px, ${offsetY}px)`;
      this.joystickKnob.classList.toggle('is-active', Math.abs(this.moveVector.x) > 0.02 || Math.abs(this.moveVector.y) > 0.02);
    }

    _getMovementInput() {
      const keyboardX = (this.hold.right ? 1 : 0) - (this.hold.left ? 1 : 0);
      const keyboardY = (this.hold.down ? 1 : 0) - (this.hold.up ? 1 : 0);
      let moveX = keyboardX + this.moveVector.x;
      let moveY = keyboardY + this.moveVector.y;
      const length = Math.hypot(moveX, moveY);
      if (length > 1) {
        moveX /= length;
        moveY /= length;
      }
      return { x: moveX, y: moveY };
    }

    _onKeyDown(event) {
      const activeElement = document.activeElement;
      const isTextInput =
        activeElement === this.chatInput ||
        ['INPUT', 'TEXTAREA'].includes((activeElement && activeElement.tagName) || '');
      if (isTextInput) return;
      if (event.repeat) return;

      const key = event.key.toLowerCase();
      if (key === 'w' || key === 'arrowup') {
        event.preventDefault();
        this.hold.up = true;
      }
      if (key === 's' || key === 'arrowdown') {
        event.preventDefault();
        this.hold.down = true;
      }
      if (key === 'a' || key === 'arrowleft') {
        event.preventDefault();
        this.hold.left = true;
      }
      if (key === 'd' || key === 'arrowright') {
        event.preventDefault();
        this.hold.right = true;
      }
      if (key === ' ') {
        event.preventDefault();
        this._handleAttack();
      }
      if (key === 'q') {
        event.preventDefault();
        this._handleSkill();
      }
      if (key === 'e') {
        event.preventDefault();
        this._handleInteract();
      }
      if (key === 'enter' && document.activeElement !== this.chatInput) {
        this.chatInput.focus();
      }
    }

    _onKeyUp(event) {
      const key = event.key.toLowerCase();
      if (key === 'w' || key === 'arrowup') this.hold.up = false;
      if (key === 's' || key === 'arrowdown') this.hold.down = false;
      if (key === 'a' || key === 'arrowleft') this.hold.left = false;
      if (key === 'd' || key === 'arrowright') this.hold.right = false;
    }

    _sendChatFromInput() {
      const value = this.chatInput.value.trim();
      if (!value) return;
      this.chatInput.value = '';
      this._pushChat(this.player.name, value, TONE.neutral);
      this._scheduleSave('chat');
    }

    _hardReset() {
      if (!window.confirm('确定要重开旅程吗？这会清空本地存档。')) return;
      window.localStorage.removeItem(CONFIG.saveKey);
      this.player = this._createDefaultPlayer();
      this.quests = this._createDefaultQuests();
      this.currentQuestIndex = 0;
      this.enemies.length = 0;
      this.pickups.length = 0;
      this.effects.length = 0;
      this.projectiles.length = 0;
      this.remotes = this._createRemotePlayers();
      this.chatMessages.length = 0;
      this.inventory = new Map([
        [
          'potion',
          {
            id: 'potion',
            name: '治疗药剂',
            icon: '🧪',
            qty: 1,
            type: 'consumable',
          },
        ],
      ]);
      this._syncInventoryCounters();
      this.bossSpawned = false;
      this._spawnInitialEnemies();
      this._syncUiDirtyAll();
      this._pushChat('系统', '旅程已重置。', TONE.warn);
      this.toast('已重开旅程。', TONE.warn);
      this._scheduleSave('reset');
    }

    _ensureInventory() {
      if (this.inventory instanceof Map) return;
      this.inventory = new Map();
      this.inventory.set('potion', {
        id: 'potion',
        name: '治疗药剂',
        icon: '🧪',
        qty: 1,
        type: 'consumable',
      });
    }

    _inventoryEntries() {
      this._ensureInventory();
      return Array.from(this.inventory.values()).sort((a, b) => a.id.localeCompare(b.id));
    }

    _getItem(id) {
      this._ensureInventory();
      return this.inventory.get(id) || null;
    }

    _addItem(id, item, qty = 1) {
      this._ensureInventory();
      const existing = this.inventory.get(id) || {
        id,
        name: item.name,
        icon: item.icon,
        qty: 0,
        type: item.type || 'item',
      };
      existing.name = item.name || existing.name || id;
      existing.icon = item.icon || existing.icon || '•';
      existing.type = item.type || existing.type || 'item';
      existing.qty += qty;
      this.inventory.set(id, existing);
      this._syncInventoryCounters();
      this.inventoryDirty = true;
      this._scheduleSave(`inventory:${id}`);
    }

    _consumeItem(id, qty = 1) {
      const item = this._getItem(id);
      if (!item || item.qty < qty) return false;
      item.qty -= qty;
      if (item.qty <= 0) {
        this.inventory.delete(id);
      } else {
        this.inventory.set(id, item);
      }
      this._syncInventoryCounters();
      this.inventoryDirty = true;
      this._scheduleSave(`consume:${id}`);
      return true;
    }

    _syncInventoryCounters() {
      this.player.shards = this._getShardCount();
      const potion = this._getItem('potion');
      this.player.potions = potion ? potion.qty : 0;
    }

    _getShardCount() {
      const item = this._getItem('starShard');
      return item ? item.qty : 0;
    }

    _activeQuest() {
      return this.quests[this.currentQuestIndex] || null;
    }

    _questStatusLabel(status) {
      switch (status) {
        case 'available':
          return '可接取';
        case 'active':
          return '进行中';
        case 'ready':
          return '可交付';
        case 'completed':
          return '已完成';
        default:
          return '未解锁';
      }
    }

    _questChipTone(status) {
      if (status === 'completed') return TONE.good;
      if (status === 'ready') return TONE.warn;
      if (status === 'active') return TONE.neutral;
      return TONE.neutral;
    }

    _questObjectives() {
      const first = this.quests[0];
      const second = this.quests[1];
      return [
        {
          title: '接取港口委托',
          detail: '前往主城港口，与海务长对话。',
          done: first.status !== 'available',
        },
        {
          title: '收集星尘碎片',
          detail: `击败星沫史莱姆，当前 ${this._getShardCount()} / ${first.target}`,
          done: this._getShardCount() >= first.target,
        },
        {
          title: '回港交付',
          detail: '回到海务长处完成第一条任务。',
          done: first.status === 'completed',
        },
        {
          title: '开启遗迹调查',
          detail: '与遗迹学者对话，解锁第二条任务。',
          done: second.status !== 'locked',
        },
        {
          title: '击败裂隙花蕾',
          detail: '在遗迹区域击败 Boss。',
          done: second.status === 'completed',
        },
      ];
    }

    _updateQuestUi() {
      const active = this._activeQuest();
      const currentQuest = active || this.quests[this.quests.length - 1];
      const status = this._getQuestUiStatus();

      this.questCompactLabel.textContent = active ? active.title : '已完成';
      this.questStateChip.textContent = this._questStatusLabel(status);
      this.questStateChip.style.background =
        status === 'completed'
          ? 'rgba(121, 202, 114, 0.16)'
          : status === 'ready'
            ? 'rgba(240, 193, 107, 0.16)'
            : 'rgba(121, 202, 114, 0.12)';
      this.questTitle.textContent = currentQuest.title;
      this.questDescription.textContent = currentQuest.description;
      this.currentGoalLabel.textContent = this._activeGoalText();

      const objectives = this._questObjectives();
      this.objectiveList.innerHTML = objectives
        .map(
          (item) => `
            <div class="objective-item ${item.done ? 'done' : ''}">
              <div class="objective-dot"></div>
              <div class="objective-copy">
                <strong>${item.title}</strong>
                <span>${item.detail}</span>
              </div>
            </div>
          `,
        )
        .join('');
      this.questDirty = false;
    }

    _getQuestUiStatus() {
      if (this.quests[1].status === 'completed') return 'completed';
      if (this.quests[1].status === 'ready') return 'ready';
      if (this.quests[1].status === 'active') return 'active';
      if (this.quests[0].status === 'completed') return 'available';
      if (this.quests[0].status === 'active') return 'active';
      if (this.quests[0].status === 'ready') return 'ready';
      return 'available';
    }

    _activeGoalText() {
      const first = this.quests[0];
      const second = this.quests[1];

      if (second.status === 'completed') {
        return '主线已完成，继续在世界里自由探索。';
      }
      if (second.status === 'ready') {
        return '回遗迹学者处交付第二条任务。';
      }
      if (second.status === 'active') {
        return '前往遗迹深处，击败裂隙花蕾。';
      }
      if (first.status === 'ready') {
        return '回港口与海务长交付星尘碎片。';
      }
      if (first.status === 'active') {
        return `收集星尘碎片 ${this._getShardCount()} / ${first.target}。`;
      }
      return '前往港口与海务长交谈。';
    }

    _setQuestProgressVisuals() {
      this.questDirty = true;
      this.fullUiDirty = true;
    }

    _updateResourceUi() {
      const hpPct = this.player.maxHp > 0 ? this.player.hp / this.player.maxHp : 0;
      const expPct = this.player.maxExp > 0 ? this.player.exp / this.player.maxExp : 0;

      this.hpText.textContent = `${formatInt(this.player.hp)} / ${formatInt(this.player.maxHp)}`;
      this.expText.textContent = `Lv.${this.player.level} · ${formatInt(this.player.exp)} / ${formatInt(this.player.maxExp)}`;
      this.goldText.textContent = formatInt(this.player.gold);
      this.shardText.textContent = formatInt(this._getShardCount());
      this.atkText.textContent = formatInt(this.player.attack);
      this.hpBar.style.width = `${clamp(hpPct, 0, 1) * 100}%`;
      this.expBar.style.width = `${clamp(expPct, 0, 1) * 100}%`;
      this.locationPill.textContent = this._locationLabel(this.currentZone);
      this.hintPill.textContent = this._hintText();
      this.nearbyLabel.textContent = this.nearbyTarget ? this.nearbyTarget.label : '没有可互动目标';
      this.inventoryCountLabel.textContent = `${this._inventoryEntries().length} / ${CONFIG.maxInventorySlots}`;
    }

    _locationLabel(zone) {
      switch (zone) {
        case 'field':
          return '浅滩试炼区';
        case 'ruin':
          return '遗迹外圈';
        default:
          return '星港主城';
      }
    }

    _hintText() {
      if (this.nearbyTarget) {
        return this.nearbyTarget.type === 'npc'
          ? `按 E 与 ${this.nearbyTarget.name} 互动`
          : `靠近 ${this.nearbyTarget.name} 可执行互动`;
      }
      if (this.quests[0].status === 'active' || this.quests[0].status === 'available') {
        return '去浅滩击败史莱姆，收集星尘碎片。';
      }
      if (this.quests[1].status === 'active') {
        return '前往遗迹深处寻找裂隙花蕾。';
      }
      return '在主城和野外自由探索。';
    }

    _updateRemoteList() {
      this.remoteCountLabel.textContent = formatInt(this.remotes.length);
      this.remoteList.innerHTML = this.remotes
        .map(
          (remote) => `
            <div class="remote-row">
              <div class="remote-avatar" style="background: linear-gradient(180deg, ${remote.color}, rgba(255, 255, 255, 0.9));">${remote.name.slice(0, 1)}</div>
              <div class="remote-copy">
                <strong>${remote.name}</strong>
                <span>${remote.emote} · ${this._locationLabel(remote.zone)}</span>
              </div>
            </div>
          `,
        )
        .join('');
      this.remoteDirty = false;
    }

    _updateInventoryUi() {
      const slots = [];
      const entries = this._inventoryEntries().slice(0, CONFIG.maxInventorySlots);
      for (let i = 0; i < CONFIG.maxInventorySlots; i += 1) {
        const item = entries[i] || null;
        if (item) {
          slots.push(`
            <div class="inventory-slot">
              <div>
                <div class="inventory-icon">${item.icon}</div>
                <div class="inventory-label">${item.name}<br>x${item.qty}</div>
              </div>
            </div>
          `);
        } else {
          slots.push(`
            <div class="inventory-slot empty">
              <div>
                <div class="inventory-icon">+</div>
                <div class="inventory-label">空位</div>
              </div>
            </div>
          `);
        }
      }
      this.inventoryGrid.innerHTML = slots.join('');
      this.inventoryDirty = false;
    }

    _updateChatUi() {
      const latest = this.chatMessages.slice(-18);
      this.chatLog.innerHTML = latest
        .map(
          (message) => `
            <div class="chat-entry">
              <div class="meta">
                <strong>${message.speaker}</strong>
                <span>${message.time}</span>
              </div>
              <div class="text">${message.text}</div>
            </div>
          `,
        )
        .join('');
      this.chatLog.scrollTop = this.chatLog.scrollHeight;
      this.chatDirty = false;
    }

    _updateZonePointer() {
      const zone = this.currentZone;
      let left = '14px';
      let top = '18px';

      if (zone === 'field') {
        left = '126px';
        top = '18px';
      } else if (zone === 'ruin') {
        left = '50%';
        top = '120px';
      }

      this.zonePointer.style.left = left;
      this.zonePointer.style.top = top;
      this.zonePointer.style.transform = zone === 'ruin' ? 'translateX(-50%)' : 'none';
    }

    _loop(timestamp) {
      if (!this.running) return;
      if (!this.lastTime) this.lastTime = timestamp;
      const dt = clamp((timestamp - this.lastTime) / 1000, 0, 0.033);
      this.lastTime = timestamp;
      this.frameCounter += 1;

      this._update(dt);
      this._render();
      this._updateHud();
      requestAnimationFrame((time) => this._loop(time));
    }

    _updateHud() {
      if (this.questDirty || this.fullUiDirty) this._updateQuestUi();
      if (this.inventoryDirty || this.fullUiDirty) this._updateInventoryUi();
      if (this.chatDirty || this.fullUiDirty) this._updateChatUi();
      if (this.remoteDirty || this.fullUiDirty) this._updateRemoteList();
      if (this.uiDirty || this.fullUiDirty) this._updateResourceUi();
      this._updateZonePointer();
      this.fullUiDirty = false;
      this.uiDirty = false;
    }

    _update(dt) {
      this.heartbeat += dt;
      this.player.attackCooldown = Math.max(0, this.player.attackCooldown - dt);
      this.player.skillCooldown = Math.max(0, this.player.skillCooldown - dt);
      this.player.dashRemaining = Math.max(0, this.player.dashRemaining - dt);

      if (this.player.dashRemaining > 0) {
        this._moveActor(this.player, this.player.dashX, this.player.dashY, CONFIG.dashSpeed, dt, true);
      } else {
        const movement = this._getMovementInput();
        const moveX = movement.x;
        const moveY = movement.y;
        if (moveX !== 0 || moveY !== 0) {
          const norm = normalize(moveX, moveY);
          this.player.facingX = norm.x;
          this.player.facingY = norm.y;
          this._moveActor(this.player, norm.x, norm.y, CONFIG.playerSpeed, dt, false);
        }
      }

      this._clampPlayer();
      this.currentZone = this._resolveZone(this.player.x, this.player.y);

      this._updateEnemies(dt);
      this._updatePickups(dt);
      this._updateEffects(dt);
      this._updateRemotes(dt);
      this._updateNearbyTarget();
      this._evaluateQuestState();
      this._autoSaveTick(dt);
      this.uiDirty = true;
    }

    _moveActor(actor, dirX, dirY, speed, dt, ignoreObstacles = false) {
      const nextX = actor.x + dirX * speed * dt;
      const nextY = actor.y + dirY * speed * dt;

      if (ignoreObstacles) {
        actor.x = nextX;
        actor.y = nextY;
        return;
      }

      const movedX = this._moveAxis(actor, nextX, actor.y, true);
      const movedY = this._moveAxis(actor, movedX, nextY, false);
      actor.x = movedY.x;
      actor.y = movedY.y;
    }

    _moveAxis(actor, x, y, xAxis) {
      const radius = actor.radius || 16;
      const clampedX = clamp(x, radius, CONFIG.worldWidth - radius);
      const clampedY = clamp(y, radius, CONFIG.worldHeight - radius);

      if (this._collides(clampedX, clampedY, radius)) {
        if (xAxis) {
          return { x: actor.x, y: actor.y };
        }
        return { x: actor.x, y: actor.y };
      }

      return { x: clampedX, y: clampedY };
    }

    _collides(x, y, radius) {
      const hitsObstacle = this.obstacles.some((rect) => {
        const nearestX = clamp(x, rect.x, rect.x + rect.w);
        const nearestY = clamp(y, rect.y, rect.y + rect.h);
        return distance(x, y, nearestX, nearestY) < radius;
      });

      return hitsObstacle;
    }

    _clampPlayer() {
      this.player.x = clamp(this.player.x, this.player.radius, CONFIG.worldWidth - this.player.radius);
      this.player.y = clamp(this.player.y, this.player.radius, CONFIG.worldHeight - this.player.radius);
    }

    _resolveZone(x, y) {
      if (x < 1100 && y < 1100) return 'city';
      if (x < 2200) return 'field';
      return 'ruin';
    }

    _updateEnemies(dt) {
      for (const enemy of this.enemies) {
        if (!enemy.alive) {
          if (enemy.respawnAt != null && performance.now() >= enemy.respawnAt) {
            enemy.alive = true;
            enemy.hp = enemy.maxHp;
            enemy.respawnAt = null;
            enemy.x = enemy.type === 'boss' ? 2540 : enemy.x;
            enemy.y = enemy.type === 'boss' ? 1520 : enemy.y;
          }
          continue;
        }

        enemy.pulse += dt * 2.2;
        const playerDistance = distance(enemy.x, enemy.y, this.player.x, this.player.y);
        const aggroRange = enemy.type === 'boss' ? 480 : 260;
        const attackRange = enemy.type === 'boss' ? 54 : 42;

        if (playerDistance < aggroRange) {
          const dir = normalize(this.player.x - enemy.x, this.player.y - enemy.y);
          enemy.vx = lerp(enemy.vx, dir.x * enemy.speed, 0.06);
          enemy.vy = lerp(enemy.vy, dir.y * enemy.speed, 0.06);
        } else {
          enemy.wanderTimer -= dt;
          if (enemy.wanderTimer <= 0) {
            enemy.targetX = clamp(enemy.x + (Math.random() - 0.5) * 280, 80, CONFIG.worldWidth - 80);
            enemy.targetY = clamp(enemy.y + (Math.random() - 0.5) * 220, 80, CONFIG.worldHeight - 80);
            enemy.wanderTimer = 2.4 + Math.random() * 2.8;
          }
          const dir = normalize(enemy.targetX - enemy.x, enemy.targetY - enemy.y);
          enemy.vx = lerp(enemy.vx, dir.x * enemy.speed * 0.66, 0.05);
          enemy.vy = lerp(enemy.vy, dir.y * enemy.speed * 0.66, 0.05);
        }

        const oldX = enemy.x;
        const oldY = enemy.y;
        enemy.x += enemy.vx * dt;
        enemy.y += enemy.vy * dt;
        if (this._collides(enemy.x, enemy.y, enemy.radius)) {
          enemy.x = oldX;
          enemy.y = oldY;
          enemy.targetX = clamp(enemy.x + (Math.random() - 0.5) * 260, 80, CONFIG.worldWidth - 80);
          enemy.targetY = clamp(enemy.y + (Math.random() - 0.5) * 260, 80, CONFIG.worldHeight - 80);
        }

        enemy.attackTimer -= dt;
        if (playerDistance < attackRange + enemy.radius && enemy.attackTimer <= 0) {
          this.player.hp = clamp(this.player.hp - enemy.damage, 0, this.player.maxHp);
          enemy.attackTimer = enemy.attackCooldown;
          this.effects.push({
            type: 'impact',
            x: this.player.x,
            y: this.player.y - 24,
            ttl: 0.48,
            color: enemy.type === 'boss' ? COLORS.red : COLORS.blue,
          });
          this._spawnFloatingText(this.player.x, this.player.y - 34, `-${enemy.damage}`, TONE.bad);
          this.toast(`${enemy.name} 造成了 ${enemy.damage} 点伤害。`, TONE.warn);
          if (this.player.hp <= 0) {
            this._onPlayerDown();
            break;
          }
        }
      }
    }

    _updatePickups(dt) {
      for (const pickup of this.pickups) {
        pickup.ttl -= dt;
        pickup.pulse += dt * 4;
        if (pickup.ttl <= 0) {
          pickup.collected = true;
          continue;
        }
        if (!pickup.collected && distance(pickup.x, pickup.y, this.player.x, this.player.y) < 36) {
          pickup.collected = true;
          this._collectPickup(pickup);
        }
      }
      this.pickups = this.pickups.filter((item) => !item.collected);
    }

    _updateEffects(dt) {
      this.effects.forEach((effect) => {
        effect.ttl -= dt;
        effect.pulse = (effect.pulse || 0) + dt * 4;
      });
      this.effects = this.effects.filter((effect) => effect.ttl > 0);
    }

    _updateRemotes(dt) {
      const roamTargets = [
        { x: 520, y: 560, zone: 'city' },
        { x: 980, y: 580, zone: 'city' },
        { x: 1520, y: 1120, zone: 'field' },
        { x: 2480, y: 1490, zone: 'ruin' },
      ];

      this.remotes.forEach((remote, index) => {
        remote.pulse += dt;
        remote.emoteTimer -= dt;
        remote.chatTimer -= dt;

        if (remote.emoteTimer <= 0) {
          const target = roamTargets[(index + this.frameCounter) % roamTargets.length];
          remote.targetX = target.x + (Math.random() - 0.5) * 120;
          remote.targetY = target.y + (Math.random() - 0.5) * 90;
          remote.emote = ['闲逛', '接任务', '聊天', '赶路', '采集'][Math.floor(Math.random() * 5)];
          remote.zone = this._resolveZone(remote.targetX, remote.targetY);
          remote.emoteTimer = 3 + Math.random() * 4;
        }

        const dir = normalize(remote.targetX - remote.x, remote.targetY - remote.y);
        remote.x += dir.x * remote.speed * dt;
        remote.y += dir.y * remote.speed * dt;
        remote.zone = this._resolveZone(remote.x, remote.y);

        if (distance(remote.x, remote.y, remote.targetX, remote.targetY) < 12) {
          remote.targetX += (Math.random() - 0.5) * 220;
          remote.targetY += (Math.random() - 0.5) * 160;
        }

        if (remote.chatTimer <= 0) {
          const line = CHAT_LINES[(index + this.frameCounter) % CHAT_LINES.length];
          this._pushChat(remote.name, line, TONE.neutral);
          remote.chatTimer = 8 + Math.random() * 10;
        }
      });
    }

    _updateNearbyTarget() {
      let nearest = null;
      let nearestDist = Infinity;

      for (const npc of this.npcs) {
        const d = distance(this.player.x, this.player.y, npc.x, npc.y);
        if (d < 126 && d < nearestDist) {
          nearestDist = d;
          nearest = {
            type: 'npc',
            id: npc.id,
            name: npc.name,
            label: `${npc.name} · ${npc.short}`,
            distance: d,
          };
        }
      }

      if (nearest) {
        this.nearbyTarget = nearest;
      } else {
        const pickup = this.pickups.find((item) => distance(this.player.x, this.player.y, item.x, item.y) < 46);
        this.nearbyTarget = pickup
          ? {
              type: 'pickup',
              id: pickup.id,
              name: pickup.label,
              label: `${pickup.label} · 可拾取`,
              distance: distance(this.player.x, this.player.y, pickup.x, pickup.y),
            }
          : null;
      }
    }

    _evaluateQuestState() {
      const first = this.quests[0];
      const second = this.quests[1];

      if (first.status === 'active' && this._getShardCount() >= first.target) {
        first.status = 'ready';
        this._pushSystemMessage('收集目标已完成，回港口交付任务。');
        this.toast('任务可交付：回海务长处交任务。', TONE.good);
        this.questDirty = true;
      }

      if (first.status === 'completed' && second.status === 'locked') {
        second.status = 'available';
        this._spawnBoss();
        this._pushSystemMessage('遗迹学者现身，可解锁第二条调查任务。');
        this.toast('第二条任务已解锁。', TONE.good);
      }

      if (second.status === 'active' && !this.bossSpawned) {
        this._spawnBoss();
      }

      if (second.status === 'active' && this._bossDefeated()) {
        second.status = 'ready';
        this._pushSystemMessage('裂隙花蕾已被击败，返回学者处交付。');
        this.toast('Boss 已击败，回遗迹学者交任务。', TONE.good);
        this.questDirty = true;
      }
    }

    _bossDefeated() {
      const boss = this.enemies.find((enemy) => enemy.type === 'boss');
      return !boss || !boss.alive;
    }

    _handleAttack() {
      if (this.player.attackCooldown > 0 || this.player.hp <= 0) return;

      this.player.attackCooldown = CONFIG.attackCooldown;
      const dir = { x: this.player.facingX, y: this.player.facingY };
      const hitEnemy = this._findBestEnemy(CONFIG.attackRange, 0.7, dir.x, dir.y);
      this.effects.push({
        type: 'slash',
        x: this.player.x + dir.x * 28,
        y: this.player.y + dir.y * 28,
        ttl: 0.18,
        angle: Math.atan2(dir.y, dir.x),
        color: COLORS.green,
      });

      if (hitEnemy) {
        const dmg = this.player.attack + Math.floor(this.player.level * 2.2);
        this._damageEnemy(hitEnemy, dmg, '普攻');
      } else {
        this.toast('挥空了，靠近一点再试。', TONE.warn);
      }
    }

    _handleSkill() {
      if (this.player.skillCooldown > 0 || this.player.hp <= 0) return;
      this.player.skillCooldown = CONFIG.skillCooldown;
      this.player.dashRemaining = CONFIG.dashDuration;
      const dir = normalize(this.player.facingX || 1, this.player.facingY || 0);
      this.player.dashX = dir.x;
      this.player.dashY = dir.y;

      const pulseRadius = 118;
      const hitEnemies = this.enemies.filter((enemy) => enemy.alive && distance(this.player.x, this.player.y, enemy.x, enemy.y) < pulseRadius);
      hitEnemies.forEach((enemy) => {
        const dmg = this.player.attack + CONFIG.skillDamageBase + this.player.level * 3;
        this._damageEnemy(enemy, dmg, '冲刺斩击');
      });

      this.effects.push({
        type: 'pulse',
        x: this.player.x,
        y: this.player.y,
        ttl: 0.28,
        radius: 10,
        color: COLORS.gold,
      });
      this.toast('技能释放：冲刺斩击。', TONE.good);
    }

    _handleInteract() {
      const target = this.nearbyTarget;
      if (!target) {
        this.toast('附近没有可互动目标。', TONE.warn);
        return;
      }

      const npc = this.npcs.find((item) => item.id === target.id);
      if (!npc) return;

      if (npc.id === 'harbor') {
        this._interactHarborMaster();
        return;
      }
      if (npc.id === 'scholar') {
        this._interactScholar();
        return;
      }
      if (npc.id === 'vendor') {
        this._interactVendor();
      }
    }

    _interactHarborMaster() {
      const first = this.quests[0];
      if (first.status === 'available') {
        first.status = 'active';
        this.questDirty = true;
        this._pushSystemMessage('已接取港口清理任务。');
        this.toast('任务已接取：港口清理。', TONE.good);
        this._scheduleSave('quest-accept');
        return;
      }

      if (first.status === 'ready') {
        if (this._getShardCount() < first.target) {
          this.toast('星尘碎片还不够。', TONE.warn);
          return;
        }
        this._consumeQuestShards(first.target);
        this._completeQuest(0);
        this.questDirty = true;
        this._pushSystemMessage('第一条任务完成，遗迹学者已解锁。');
        this.toast('已完成第一条任务。', TONE.good);
        return;
      }

      if (first.status === 'completed') {
        this.toast('港口已经收拾得差不多了。', TONE.neutral);
        return;
      }

      this.toast('先收集星尘碎片，再来交任务。', TONE.warn);
    }

    _interactScholar() {
      const second = this.quests[1];
      if (this.quests[0].status !== 'completed') {
        this.toast('先去完成港口清理。', TONE.warn);
        return;
      }

      if (second.status === 'available') {
        second.status = 'active';
        this.questDirty = true;
        this._spawnBoss();
        this._pushSystemMessage('遗迹调查任务已开启，前往遗迹深处。');
        this.toast('任务已接取：遗迹回声。', TONE.good);
        this._scheduleSave('quest-accept-2');
        return;
      }

      if (second.status === 'ready') {
        this._completeQuest(1);
        this.questDirty = true;
        this._pushSystemMessage('遗迹调查完成。');
        this.toast('第二条任务完成。', TONE.good);
        return;
      }

      if (second.status === 'completed') {
        this.toast('遗迹的秘密已经记录完毕。', TONE.neutral);
        return;
      }

      this.toast('先击败裂隙花蕾。', TONE.warn);
    }

    _interactVendor() {
      const item = this._getItem('potion');
      if (item && item.qty > 0) {
        this.toast(`你现在有 ${item.qty} 瓶治疗药剂。`, TONE.neutral);
      } else {
        this._addItem(
          'potion',
          {
            name: '治疗药剂',
            icon: '🧪',
            type: 'consumable',
          },
          1,
        );
        this.toast('补给员赠送了一瓶治疗药剂。', TONE.good);
      }
    }

    _completeQuest(index) {
      const quest = this.quests[index];
      quest.status = 'completed';
      if (index === 0) {
        this.player.gold += quest.rewardGold;
        this._grantExp(quest.rewardExp);
        this._addItem('potion', { name: '治疗药剂', icon: '🧪', type: 'consumable' }, 1);
        this._pushChat('系统', '星港旅团：你完成了港口清理，世界向你敞开了更多区域。', TONE.good);
      }
      if (index === 1) {
        this.player.gold += quest.rewardGold;
        this._grantExp(quest.rewardExp);
        this._addItem('relic', { name: '遗迹徽记', icon: '🔶', type: 'quest' }, 1);
        this._pushChat('系统', '遗迹学者：你已经证明了自己有探索更深层世界的资格。', TONE.good);
      }
      this.currentQuestIndex = Math.min(index + 1, this.quests.length - 1);
      this.questDirty = true;
      this.inventoryDirty = true;
      this.uiDirty = true;
      this._scheduleSave(`quest-complete:${quest.id}`);
    }

    _consumeQuestShards(count) {
      const item = this._getItem('starShard');
      if (!item) return;
      item.qty = Math.max(0, item.qty - count);
      if (item.qty === 0) {
        this.inventory.delete('starShard');
      } else {
        this.inventory.set('starShard', item);
      }
      this._syncInventoryCounters();
      this.inventoryDirty = true;
    }

    _usePotion() {
      if (this.player.hp >= this.player.maxHp) {
        this.toast('生命已满，不需要治疗。', TONE.neutral);
        return;
      }
      if (!this._consumeItem('potion')) {
        this.toast('没有治疗药剂。', TONE.warn);
        return;
      }
      const healed = Math.min(this.player.maxHp - this.player.hp, 45);
      this.player.hp += healed;
      this._spawnFloatingText(this.player.x, this.player.y - 44, `+${healed}`, TONE.good);
      this.toast(`使用治疗药剂，回复 ${healed} 点生命。`, TONE.good);
      this._scheduleSave('potion');
    }

    _grantExp(amount) {
      this.player.exp += amount;
      while (this.player.exp >= this.player.maxExp) {
        this.player.exp -= this.player.maxExp;
        this.player.level += 1;
        this.player.maxExp = Math.floor(this.player.maxExp * 1.25);
        this.player.maxHp += 16;
        this.player.hp = this.player.maxHp;
        this.player.attack += 4;
        this.toast(`升级到 Lv.${this.player.level}！`, TONE.good);
        this._spawnFloatingText(this.player.x, this.player.y - 54, `Lv.${this.player.level}`, TONE.good);
      }
    }

    _findBestEnemy(range, cone = 1, fx = 1, fy = 0) {
      let best = null;
      let bestScore = Infinity;
      const facing = normalize(fx, fy);
      for (const enemy of this.enemies) {
        if (!enemy.alive) continue;
        const d = distance(this.player.x, this.player.y, enemy.x, enemy.y);
        if (d > range) continue;
        const dir = normalize(enemy.x - this.player.x, enemy.y - this.player.y);
        const dot = dir.x * facing.x + dir.y * facing.y;
        if (dot < cone) continue;
        if (d < bestScore) {
          bestScore = d;
          best = enemy;
        }
      }
      return best;
    }

    _damageEnemy(enemy, amount, sourceLabel) {
      if (!enemy.alive) return;
      enemy.hp -= amount;
      this._spawnFloatingText(enemy.x, enemy.y - enemy.radius - 10, `-${amount}`, TONE.bad);
      this.effects.push({
        type: 'hit',
        x: enemy.x,
        y: enemy.y,
        ttl: 0.18,
        color: enemy.type === 'boss' ? COLORS.red : COLORS.gold,
      });
      if (enemy.hp <= 0) {
        enemy.alive = false;
        enemy.respawnAt = performance.now() + (enemy.type === 'boss' ? 45_000 : 22_000);
        this._onEnemyDefeated(enemy);
      } else if (sourceLabel) {
        this.toast(`${sourceLabel} 命中 ${enemy.name}。`, TONE.good);
      }
    }

    _onEnemyDefeated(enemy) {
      const isBoss = enemy.type === 'boss';
      const goldDrop = isBoss ? 40 : 10 + Math.floor(Math.random() * 8);
      this.player.gold += goldDrop;
      this._grantExp(isBoss ? 36 : 18);
      this._spawnFloatingText(enemy.x, enemy.y - 12, `+${goldDrop} 金币`, TONE.good);

      if (!isBoss) {
        this._spawnPickup({
          type: 'starShard',
          label: '星尘碎片',
          icon: '✦',
          qty: 1,
          x: enemy.x + (Math.random() - 0.5) * 26,
          y: enemy.y + (Math.random() - 0.5) * 26,
          ttl: 22,
        });

        if (Math.random() < 0.25) {
          this._spawnPickup({
            type: 'potion',
            label: '治疗药剂',
            icon: '🧪',
            qty: 1,
            x: enemy.x + (Math.random() - 0.5) * 22,
            y: enemy.y + (Math.random() - 0.5) * 22,
            ttl: 24,
          });
        }
      } else {
        this._spawnPickup({
          type: 'relic',
          label: '遗迹徽记',
          icon: '🔶',
          qty: 1,
          x: enemy.x,
          y: enemy.y - 10,
          ttl: 30,
        });
        const second = this.quests[1];
        if (second.status === 'active') {
          second.status = 'ready';
          this.questDirty = true;
        }
        this._pushSystemMessage('裂隙花蕾已被击败，返回遗迹学者处交付。');
        this.toast('Boss 被击败，快回去交任务。', TONE.good);
      }
      this._scheduleSave(`enemy:${enemy.type}`);
    }

    _spawnPickup({ type, label, icon, qty, x, y, ttl }) {
      this.pickups.push({
        id: makeId('pickup'),
        type,
        label,
        icon,
        qty,
        x,
        y,
        ttl,
        pulse: 0,
        collected: false,
      });
    }

    _collectPickup(pickup) {
      if (pickup.type === 'starShard') {
        this._addItem('starShard', { name: '星尘碎片', icon: '✦', type: 'quest' }, pickup.qty);
        this._pushFloatingText(pickup.x, pickup.y - 20, `+${pickup.qty} ${pickup.label}`, TONE.good);
        this._pushSystemMessage(`获得 ${pickup.label}。`);
        this.toast(`拾取 ${pickup.label}。`, TONE.good);
      } else if (pickup.type === 'potion') {
        this._addItem('potion', { name: '治疗药剂', icon: '🧪', type: 'consumable' }, pickup.qty);
        this._pushSystemMessage('获得治疗药剂。');
        this.toast('获得治疗药剂。', TONE.good);
      } else {
        this._addItem('relic', { name: '遗迹徽记', icon: '🔶', type: 'quest' }, pickup.qty);
        this._pushSystemMessage('获得遗迹徽记。');
        this.toast('获得遗迹徽记。', TONE.good);
      }
      this.inventoryDirty = true;
      this._scheduleSave(`pickup:${pickup.type}`);
    }

    _spawnFloatingText(x, y, text, tone) {
      this.effects.push({
        type: 'text',
        x,
        y,
        text,
        ttl: 0.9,
        tone,
      });
    }

    _pushFloatingText(x, y, text, tone) {
      this._spawnFloatingText(x, y, text, tone);
    }

    _pushSystemMessage(text) {
      this._pushChat('系统', text, TONE.good);
    }

    _pushChat(speaker, text, tone = TONE.neutral) {
      this.chatMessages.push({
        id: makeId('chat'),
        speaker,
        text,
        tone,
        time: nowIso(),
      });
      if (this.chatMessages.length > 28) {
        this.chatMessages.splice(0, this.chatMessages.length - 28);
      }
      this.chatDirty = true;
      this.toastLine.textContent = text;
    }

    toast(message, tone = TONE.neutral) {
      const toast = document.createElement('div');
      toast.className = 'toast';
      toast.textContent = message;
      if (tone === TONE.good) {
        toast.style.borderColor = 'rgba(121, 202, 114, 0.34)';
      } else if (tone === TONE.warn) {
        toast.style.borderColor = 'rgba(240, 193, 107, 0.34)';
      } else if (tone === TONE.bad) {
        toast.style.borderColor = 'rgba(255, 129, 129, 0.34)';
      }
      this.toastLayer.appendChild(toast);
      window.setTimeout(() => {
        toast.remove();
      }, 2800);
    }

    _autoSaveTick(dt) {
      this.saveTimer += dt * 1000;
      if (this.savePending && this.saveTimer >= CONFIG.autosaveInterval) {
        this.saveTimer = 0;
        this.savePending = false;
        void this._persist();
      }
    }

    _scheduleSave(reason) {
      this.savePending = true;
      this.saveTimer = CONFIG.autosaveInterval - 1000;
      if (reason) {
        this.lastSaveReason = reason;
      }
    }

    async _persist() {
      const snapshot = this._buildSnapshot();
      await this.bridge.saveProgress(snapshot);
      this.savePending = false;
    }

    _buildSnapshot() {
      return {
        version: 1,
        player: {
          name: this.player.name,
          x: this.player.x,
          y: this.player.y,
          level: this.player.level,
          exp: this.player.exp,
          maxExp: this.player.maxExp,
          hp: this.player.hp,
          maxHp: this.player.maxHp,
          gold: this.player.gold,
          attack: this.player.attack,
          shards: this.player.shards,
          potions: this.player.potions,
        },
        quests: this.quests,
        inventory: Object.fromEntries(
          this._inventoryEntries().map((item) => [
            item.id,
            {
              name: item.name,
              icon: item.icon,
              qty: item.qty,
              type: item.type,
            },
          ]),
        ),
        chatMessages: this.chatMessages.slice(-18),
        remotes: this.remotes.map((remote) => ({
          name: remote.name,
          x: remote.x,
          y: remote.y,
          targetX: remote.targetX,
          targetY: remote.targetY,
          color: remote.color,
          emote: remote.emote,
          emoteTimer: remote.emoteTimer,
          chatTimer: remote.chatTimer,
          zone: remote.zone,
        })),
        currentQuestIndex: this.currentQuestIndex,
        currentZone: this.currentZone,
        bossSpawned: this.bossSpawned,
      };
    }

    async _hydrateAndPersistLater() {
      await this._persist();
    }

    async _scheduleImmediateSave() {
      await this._persist();
    }

    _onPlayerDown() {
      this.player.hp = 1;
      this.player.x = 560;
      this.player.y = 560;
      this.player.vx = 0;
      this.player.vy = 0;
      this.player.dashRemaining = 0;
      this.player.attackCooldown = 1.2;
      this.player.skillCooldown = 2.4;
      this.toast('你被击倒了，已返回主城。', TONE.warn);
      this._pushSystemMessage('主城的守望者将你送回了安全区。');
      this._spawnFloatingText(this.player.x, this.player.y - 36, '复活', TONE.warn);
      this._scheduleSave('respawn');
    }

    _fitCanvas() {
      const parent = this.canvas.parentElement;
      const rect = parent.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const width = Math.floor(rect.width * dpr);
      const height = Math.floor(rect.height * dpr);

      if (this.canvas.width !== width || this.canvas.height !== height) {
        this.canvas.width = width;
        this.canvas.height = height;
      }

      this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      this.canvas.style.height = `${Math.max(460, rect.width * 0.46)}px`;
      this._syncJoystickKnob();
    }

    _render() {
      const ctx = this.ctx;
      const canvasWidth = this.canvas.clientWidth;
      const canvasHeight = this.canvas.clientHeight;
      const camX = clamp(this.player.x - canvasWidth / 2, 0, CONFIG.worldWidth - canvasWidth);
      const camY = clamp(this.player.y - canvasHeight / 2, 0, CONFIG.worldHeight - canvasHeight);
      this.camera.x = camX;
      this.camera.y = camY;

      ctx.clearRect(0, 0, canvasWidth, canvasHeight);
      this._drawSky(ctx, canvasWidth, canvasHeight);
      this._drawTerrain(ctx, camX, camY, canvasWidth, canvasHeight);
      this._drawObstacles(ctx, camX, camY);
      this._drawDecorations(ctx, camX, camY);
      this._drawPickups(ctx, camX, camY);
      this._drawNpcs(ctx, camX, camY);
      this._drawRemotePlayers(ctx, camX, camY);
      this._drawEnemies(ctx, camX, camY);
      this._drawEffects(ctx, camX, camY);
      this._drawPlayer(ctx, camX, camY);
      this._drawMinimap(ctx, canvasWidth, canvasHeight);
    }

    _drawSky(ctx, width, height) {
      const gradient = ctx.createLinearGradient(0, 0, 0, height);
      gradient.addColorStop(0, '#25392f');
      gradient.addColorStop(0.45, '#1e2f25');
      gradient.addColorStop(1, '#16211b');
      ctx.fillStyle = gradient;
      ctx.fillRect(0, 0, width, height);

      ctx.fillStyle = 'rgba(121, 202, 114, 0.05)';
      for (let i = 0; i < 24; i += 1) {
        const x = (i * 113) % width;
        const y = (i * 61) % height;
        ctx.beginPath();
        ctx.arc(x, y, 1.5 + (i % 3) * 0.4, 0, Math.PI * 2);
        ctx.fill();
      }
    }

    _tileTypeAt(wx, wy) {
      if (this._isWater(wx, wy)) return 'water';
      const cityLine = wx < 1100 && wy < 1100;
      const ruinLine = wx > 2200;
      if (cityLine) {
        const road = this._roadBlend(wx, wy, 260, 900, 1120, 1080);
        return road > 0.58 ? 'city-road' : 'city-grass';
      }
      if (ruinLine) {
        const road = this._roadBlend(wx, wy, 2200, 1080, 2810, 1360);
        return road > 0.62 ? 'ruin-road' : 'ruin-stone';
      }
      const fieldRoad = this._roadBlend(wx, wy, 1020, 1060, 2220, 1250);
      return fieldRoad > 0.63 ? 'field-road' : 'field-grass';
    }

    _roadBlend(px, py, x1, y1, x2, y2) {
      const a = x2 - x1;
      const b = y2 - y1;
      const l2 = a * a + b * b || 1;
      let t = ((px - x1) * a + (py - y1) * b) / l2;
      t = clamp(t, 0, 1);
      const nx = x1 + t * a;
      const ny = y1 + t * b;
      const d = distance(px, py, nx, ny);
      return 1 - clamp(d / 180, 0, 1);
    }

    _isWater(wx, wy) {
      const ponds = [
        { x: 410, y: 840, r: 150 },
        { x: 1660, y: 620, r: 120 },
      ];
      return ponds.some((pond) => distance(wx, wy, pond.x, pond.y) < pond.r);
    }

    _drawTerrain(ctx, camX, camY, width, height) {
      const tile = CONFIG.tileSize;
      const startX = Math.max(0, Math.floor(camX / tile) - 1);
      const startY = Math.max(0, Math.floor(camY / tile) - 1);
      const endX = Math.min(Math.ceil((camX + width) / tile) + 1, Math.ceil(CONFIG.worldWidth / tile));
      const endY = Math.min(Math.ceil((camY + height) / tile) + 1, Math.ceil(CONFIG.worldHeight / tile));

      for (let ty = startY; ty < endY; ty += 1) {
        for (let tx = startX; tx < endX; tx += 1) {
          const wx = tx * tile;
          const wy = ty * tile;
          const t = this._tileTypeAt(wx + tile * 0.5, wy + tile * 0.5);
          let fill = '#21412f';
          switch (t) {
            case 'water':
              fill = '#1c4e6c';
              break;
            case 'city-road':
              fill = '#535649';
              break;
            case 'field-road':
              fill = '#5b6947';
              break;
            case 'ruin-road':
              fill = '#645d55';
              break;
            case 'city-grass':
              fill = '#294833';
              break;
            case 'field-grass':
              fill = '#2b5632';
              break;
            case 'ruin-stone':
              fill = '#424341';
              break;
            default:
              fill = '#2a4b34';
              break;
          }

          const noise = seededNoise(tx, ty, 18);
          if (t !== 'water') {
            fill = this._shade(fill, noise * 18 - 9);
          }

          ctx.fillStyle = fill;
          ctx.fillRect(wx - camX, wy - camY, tile + 1, tile + 1);

          if (t === 'water') {
            ctx.fillStyle = 'rgba(121, 202, 114, 0.12)';
            ctx.fillRect(wx - camX + 8, wy - camY + 8, tile - 16, tile - 16);
          }
        }
      }
    }

    _shade(hex, amount) {
      const parts = hex.replace('#', '').match(/.{2}/g) || ['00', '00', '00'];
      const rgb = parts.map((part) => clamp(parseInt(part, 16) + amount, 0, 255));
      return `rgb(${rgb[0]}, ${rgb[1]}, ${rgb[2]})`;
    }

    _drawObstacles(ctx, camX, camY) {
      for (const obstacle of this.obstacles) {
        const x = obstacle.x - camX;
        const y = obstacle.y - camY;
        if (x < -220 || y < -220 || x > this.canvas.clientWidth + 220 || y > this.canvas.clientHeight + 220) continue;

        ctx.save();
        ctx.translate(x, y);
        if (obstacle.type === 'house') {
          ctx.fillStyle = '#4a5b3f';
          ctx.fillRect(0, 24, obstacle.w, obstacle.h - 24);
          ctx.fillStyle = '#2f3b2c';
          ctx.fillRect(16, 0, obstacle.w - 32, 30);
          ctx.fillStyle = '#d7eaa0';
          ctx.fillRect(24, 44, 36, 26);
          ctx.fillRect(obstacle.w - 60, 44, 36, 26);
        } else if (obstacle.type === 'dock') {
          ctx.fillStyle = '#5c513f';
          ctx.fillRect(0, 0, obstacle.w, obstacle.h);
          ctx.fillStyle = '#2d241c';
          ctx.fillRect(0, obstacle.h - 18, obstacle.w, 18);
        } else if (obstacle.type === 'road-block') {
          ctx.fillStyle = '#66735b';
          ctx.fillRect(0, 0, obstacle.w, obstacle.h);
          ctx.fillStyle = 'rgba(255,255,255,0.08)';
          ctx.fillRect(14, 14, obstacle.w - 28, obstacle.h - 28);
        } else if (obstacle.type === 'ruin-wall') {
          ctx.fillStyle = '#585e58';
          ctx.fillRect(0, 0, obstacle.w, obstacle.h);
          ctx.fillStyle = '#808981';
          ctx.fillRect(8, 8, obstacle.w - 16, obstacle.h - 16);
        } else if (obstacle.type === 'stone') {
          ctx.fillStyle = '#64655f';
          ctx.fillRect(0, 0, obstacle.w, obstacle.h);
          ctx.fillStyle = '#8a8e84';
          ctx.fillRect(12, 12, obstacle.w - 24, obstacle.h - 24);
        }
        ctx.restore();
      }
    }

    _drawDecorations(ctx, camX, camY) {
      for (const deco of this.decorations) {
        const dx = deco.x - camX;
        const dy = deco.y - camY;
        if (dx < -60 || dy < -60 || dx > this.canvas.clientWidth + 60 || dy > this.canvas.clientHeight + 60) continue;
        ctx.save();
        ctx.translate(dx, dy);
        if (deco.kind === 'tree') {
          ctx.fillStyle = 'rgba(15, 24, 20, 0.38)';
          ctx.beginPath();
          ctx.ellipse(0, 14, 16, 8, 0, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#2f6b3a';
          ctx.beginPath();
          ctx.arc(0, -4, 18 + Math.sin(deco.seed * 12) * 3, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#7edc76';
          ctx.beginPath();
          ctx.arc(-5, -8, 4, 0, Math.PI * 2);
          ctx.fill();
        } else if (deco.kind === 'stone') {
          ctx.fillStyle = 'rgba(15, 20, 17, 0.42)';
          ctx.beginPath();
          ctx.ellipse(0, 10, 14, 6, 0, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#5f665d';
          ctx.beginPath();
          ctx.moveTo(-10, 8);
          ctx.lineTo(0, -10);
          ctx.lineTo(12, 6);
          ctx.closePath();
          ctx.fill();
        } else if (deco.kind === 'flower') {
          ctx.fillStyle = 'rgba(15, 20, 17, 0.24)';
          ctx.beginPath();
          ctx.ellipse(0, 8, 10, 5, 0, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#ffd779';
          ctx.beginPath();
          ctx.arc(0, -2, 3, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#e39bff';
          for (let i = 0; i < 5; i += 1) {
            const angle = (Math.PI * 2 * i) / 5;
            ctx.beginPath();
            ctx.arc(Math.cos(angle) * 6, Math.sin(angle) * 6 - 2, 3, 0, Math.PI * 2);
            ctx.fill();
          }
        } else if (deco.kind === 'lamp') {
          ctx.strokeStyle = '#c8d4be';
          ctx.lineWidth = 3;
          ctx.beginPath();
          ctx.moveTo(0, 12);
          ctx.lineTo(0, -12);
          ctx.stroke();
          ctx.fillStyle = '#f0c16b';
          ctx.beginPath();
          ctx.arc(0, -16, 5, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = 'rgba(240, 193, 107, 0.22)';
          ctx.beginPath();
          ctx.arc(0, -16, 14, 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
      }
    }

    _drawNpcs(ctx, camX, camY) {
      for (const npc of this.npcs) {
        const x = npc.x - camX;
        const y = npc.y - camY;
        const hover = distance(this.player.x, this.player.y, npc.x, npc.y) < 130;
        this._drawActorBase(ctx, x, y, 20, npc.color, hover ? 1.08 : 1);
        this._drawNameplate(ctx, x, y - 34, npc.name, hover ? '#ffffff' : COLORS.textSoft);
        const questIcon = npc.id === 'harbor'
          ? this.quests[0].status === 'available'
            ? '!'
            : this.quests[0].status === 'ready'
              ? '?'
              : '✓'
          : npc.id === 'scholar'
            ? this.quests[1].status === 'available'
              ? '!'
              : this.quests[1].status === 'ready'
                ? '?'
                : '✓'
            : '✚';
        this._drawBadge(ctx, x + 20, y - 10, questIcon, npc.id === 'vendor' ? COLORS.blue : COLORS.gold);
      }
    }

    _drawRemotePlayers(ctx, camX, camY) {
      for (const remote of this.remotes) {
        const x = remote.x - camX;
        const y = remote.y - camY;
        this._drawActorBase(ctx, x, y, 16, remote.color, 1);
        this._drawNameplate(ctx, x, y - 30, remote.name, '#ffffff');
        this._drawBadge(ctx, x + 18, y - 8, remote.emote.slice(0, 1), '#ffffff');
      }
    }

    _drawEnemies(ctx, camX, camY) {
      for (const enemy of this.enemies) {
        if (!enemy.alive) continue;
        const x = enemy.x - camX;
        const y = enemy.y - camY;
        if (enemy.type === 'boss') {
          const pulse = 1 + Math.sin(enemy.pulse) * 0.05;
          this._drawActorBase(ctx, x, y, enemy.radius, '#b77eff', pulse);
          ctx.save();
          ctx.translate(x, y);
          ctx.fillStyle = 'rgba(183, 126, 255, 0.2)';
          ctx.beginPath();
          ctx.arc(0, 0, enemy.radius + 26, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = '#fff1bf';
          ctx.beginPath();
          ctx.arc(0, -4, 8, 0, Math.PI * 2);
          ctx.fill();
          ctx.restore();
        } else {
          const pulse = 1 + Math.sin(enemy.pulse * 2) * 0.04;
          this._drawActorBase(ctx, x, y, enemy.radius, '#7edc76', pulse);
        }

        this._drawNameplate(ctx, x, y - enemy.radius - 16, enemy.name, enemy.type === 'boss' ? '#f0d7ff' : '#dff8d8');
        this._drawEnemyHp(ctx, x, y - enemy.radius - 6, enemy.hp, enemy.maxHp, enemy.type === 'boss');
      }
    }

    _drawPlayer(ctx, camX, camY) {
      const x = this.player.x - camX;
      const y = this.player.y - camY;
      const pulse = 1 + Math.sin(this.heartbeat * 7) * 0.02;
      this._drawActorBase(ctx, x, y, this.player.radius, '#e8fff0', pulse);
      ctx.save();
      ctx.translate(x, y);
      ctx.rotate(Math.atan2(this.player.facingY, this.player.facingX));
      ctx.fillStyle = '#79ca72';
      ctx.beginPath();
      ctx.moveTo(14, -2);
      ctx.lineTo(28, 0);
      ctx.lineTo(14, 4);
      ctx.closePath();
      ctx.fill();
      ctx.restore();
      this._drawNameplate(ctx, x, y - 34, this.player.name, '#ffffff');
    }

    _drawActorBase(ctx, x, y, radius, color, scale = 1) {
      ctx.save();
      ctx.translate(x, y);
      ctx.scale(scale, scale);
      ctx.fillStyle = 'rgba(0, 0, 0, 0.3)';
      ctx.beginPath();
      ctx.ellipse(0, radius * 0.7, radius * 1.1, radius * 0.45, 0, 0, Math.PI * 2);
      ctx.fill();
      const gradient = ctx.createRadialGradient(-radius * 0.3, -radius * 0.5, 2, 0, 0, radius * 1.2);
      gradient.addColorStop(0, '#ffffff');
      gradient.addColorStop(0.2, color);
      gradient.addColorStop(1, this._shade(color, -36));
      ctx.fillStyle = gradient;
      ctx.beginPath();
      ctx.arc(0, 0, radius, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = 'rgba(255, 255, 255, 0.16)';
      ctx.beginPath();
      ctx.arc(-radius * 0.28, -radius * 0.26, radius * 0.25, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    _drawNameplate(ctx, x, y, name, color) {
      ctx.save();
      ctx.font = '700 12px "Segoe UI", "PingFang SC", sans-serif';
      const width = ctx.measureText(name).width + 18;
      const px = x - width / 2;
      const py = y - 14;
      ctx.fillStyle = 'rgba(0, 0, 0, 0.44)';
      ctx.beginPath();
      ctx.roundRect(px, py, width, 22, 999);
      ctx.fill();
      ctx.fillStyle = color;
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText(name, x, py + 11);
      ctx.restore();
    }

    _drawBadge(ctx, x, y, label, color) {
      ctx.save();
      ctx.font = '800 12px "Segoe UI", sans-serif';
      const width = Math.max(20, ctx.measureText(label).width + 14);
      ctx.fillStyle = color;
      ctx.beginPath();
      ctx.roundRect(x, y, width, 20, 999);
      ctx.fill();
      ctx.fillStyle = '#0d140f';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText(label, x + width / 2, y + 10);
      ctx.restore();
    }

    _drawEnemyHp(ctx, x, y, hp, maxHp, boss) {
      const width = boss ? 56 : 42;
      const ratio = clamp(hp / maxHp, 0, 1);
      ctx.save();
      ctx.fillStyle = 'rgba(0, 0, 0, 0.36)';
      ctx.beginPath();
      ctx.roundRect(x - width / 2, y, width, 6, 999);
      ctx.fill();
      ctx.fillStyle = boss ? '#ffd27b' : '#79ca72';
      ctx.beginPath();
      ctx.roundRect(x - width / 2, y, width * ratio, 6, 999);
      ctx.fill();
      ctx.restore();
    }

    _drawPickups(ctx, camX, camY) {
      for (const pickup of this.pickups) {
        const x = pickup.x - camX;
        const y = pickup.y - camY;
        const pulse = 1 + Math.sin(pickup.pulse * 2.8) * 0.08;
        ctx.save();
        ctx.translate(x, y);
        ctx.scale(pulse, pulse);
        ctx.fillStyle = 'rgba(0, 0, 0, 0.26)';
        ctx.beginPath();
        ctx.ellipse(0, 10, 10, 5, 0, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = pickup.type === 'potion' ? '#78c8ff' : pickup.type === 'relic' ? '#f0c16b' : '#79ca72';
        ctx.beginPath();
        ctx.arc(0, 0, 10, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = '#ffffff';
        ctx.font = '900 11px "Segoe UI", sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(pickup.icon, 0, -1);
        ctx.restore();
      }
    }

    _drawEffects(ctx, camX, camY) {
      for (const effect of this.effects) {
        const x = effect.x - camX;
        const y = effect.y - camY;
        const progress = 1 - clamp(effect.ttl / 0.9, 0, 1);

        if (effect.type === 'slash') {
          ctx.save();
          ctx.translate(x, y);
          ctx.rotate(effect.angle || 0);
          ctx.strokeStyle = effect.color || COLORS.green;
          ctx.lineWidth = 5;
          ctx.globalAlpha = 1 - progress;
          ctx.beginPath();
          ctx.arc(0, 0, 34 + progress * 18, -0.85, 0.85);
          ctx.stroke();
          ctx.restore();
        } else if (effect.type === 'pulse') {
          ctx.save();
          ctx.translate(x, y);
          ctx.strokeStyle = effect.color || COLORS.gold;
          ctx.lineWidth = 4;
          ctx.globalAlpha = 1 - progress;
          ctx.beginPath();
          ctx.arc(0, 0, 20 + progress * 80, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
        } else if (effect.type === 'impact' || effect.type === 'hit') {
          ctx.save();
          ctx.translate(x, y);
          ctx.strokeStyle = effect.color || COLORS.red;
          ctx.lineWidth = 3;
          ctx.globalAlpha = 1 - progress;
          ctx.beginPath();
          ctx.arc(0, 0, 12 + progress * 18, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
        } else if (effect.type === 'text') {
          ctx.save();
          ctx.fillStyle = effect.tone === TONE.good ? '#b7ffbc' : effect.tone === TONE.warn ? '#ffe08b' : '#ffffff';
          ctx.font = '800 14px "Segoe UI", "PingFang SC", sans-serif';
          ctx.textAlign = 'center';
          ctx.globalAlpha = 1 - progress;
          ctx.fillText(effect.text, x, y - progress * 26);
          ctx.restore();
        }
      }
    }

    _drawMinimap(ctx, width, height) {
      const mapW = 176;
      const mapH = 108;
      const x = width - mapW - 16;
      const y = 16;

      ctx.save();
      ctx.fillStyle = 'rgba(0, 0, 0, 0.34)';
      ctx.beginPath();
      ctx.roundRect(x, y, mapW, mapH, 18);
      ctx.fill();

      ctx.strokeStyle = 'rgba(255, 255, 255, 0.08)';
      ctx.lineWidth = 1;
      ctx.strokeRect(x + 10, y + 10, mapW - 20, mapH - 20);

      const scaleX = (mapW - 22) / CONFIG.worldWidth;
      const scaleY = (mapH - 22) / CONFIG.worldHeight;
      const px = x + 11 + this.player.x * scaleX;
      const py = y + 11 + this.player.y * scaleY;

      this.obstacles.forEach((obstacle) => {
        ctx.fillStyle = 'rgba(255,255,255,0.05)';
        ctx.fillRect(x + 11 + obstacle.x * scaleX, y + 11 + obstacle.y * scaleY, obstacle.w * scaleX, obstacle.h * scaleY);
      });

      this.enemies.forEach((enemy) => {
        if (!enemy.alive) return;
        ctx.fillStyle = enemy.type === 'boss' ? '#d18cff' : '#79ca72';
        ctx.beginPath();
        ctx.arc(x + 11 + enemy.x * scaleX, y + 11 + enemy.y * scaleY, enemy.type === 'boss' ? 3.5 : 2.2, 0, Math.PI * 2);
        ctx.fill();
      });

      this.remotes.forEach((remote) => {
        ctx.fillStyle = remote.color;
        ctx.beginPath();
        ctx.arc(x + 11 + remote.x * scaleX, y + 11 + remote.y * scaleY, 2.4, 0, Math.PI * 2);
        ctx.fill();
      });

      ctx.fillStyle = '#ffffff';
      ctx.beginPath();
      ctx.arc(px, py, 3.6, 0, Math.PI * 2);
      ctx.fill();

      ctx.restore();
    }

    _updateCanvasSizeHint() {
      const rect = this.canvas.getBoundingClientRect();
      const desiredHeight = Math.max(460, rect.width * 0.46);
      if (Math.abs(rect.height - desiredHeight) > 2) {
        this.canvas.style.height = `${desiredHeight}px`;
      }
    }

    _pushBootToast() {
      this.toast('旅人，欢迎来到星港。', TONE.good);
    }
  }

  function boot() {
    const app = new GameApp();
    window.__seiboxMmoLite = app;
    setTimeout(() => {
      app._pushBootToast();
    }, 400);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();
