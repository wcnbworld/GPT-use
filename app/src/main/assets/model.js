(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.PetModel = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  const clamp = value => Math.max(0, Math.min(100, value));
  const titles = { feed: '分享了一份小点心', touch: '轻轻摸了摸脑袋', sleep: '一起进入休息时间', wake: '桌宠醒来了', walk: '一起散了一会儿步', happy: '分享了一点好心情' };
  function create(now) {
    return { hunger: 78, energy: 86, mood: 92, action: 'idle', actionUntil: 0, interactions: 0,
      companionSeconds: 0, focusSeconds: 0, focusDeadline: 0, focusRemaining: 0, focusDuration: 0, lastTick: now,
      overlayActive: false, overlayPermission: false, native: false, journal: [],
      size: 128, opacity: 100, touchThrough: false, snap: true, edgeMode: 'head', wander: false, quiet: false, reduceMotion: false,
      appearance: "q", customActions: {}, customActionsByPack: { q: {}, normal: {} }, frameRevision: 0 };
  }
  function event(state, title, kind, now) {
    state.journal.unshift({ title, kind, time: now }); state.journal = state.journal.slice(0, 50);
  }
  function tick(state, now) {
    if (now < state.lastTick) state.lastTick = now;
    const minutes = Math.floor((now - state.lastTick) / 60000);
    if (minutes > 0) {
      const steps = Math.min(60, minutes);
      state.hunger = clamp(state.hunger - steps); state.mood = clamp(state.mood - steps);
      state.energy = clamp(state.energy + (state.action === 'sleep' ? steps * 3 : -steps));
      if (state.overlayActive) state.companionSeconds += minutes * 60;
      state.lastTick += minutes * 60000;
    }
    if (state.actionUntil > 0 && now >= state.actionUntil) { state.action = 'idle'; state.actionUntil = 0; }
    if (state.focusDeadline > 0 && now >= state.focusDeadline) {
      state.focusSeconds += state.focusRemaining / 1000;
      state.focusDeadline = 0; state.focusRemaining = 0; state.mood = clamp(state.mood + 8);
      event(state, '完成了一段专注', 'focus', now);
    }
    return state;
  }
  function interact(state, kind, now) {
    if (!titles[kind]) return state;
    tick(state, now);
    if (kind === 'feed') { state.hunger = clamp(state.hunger + 16); state.mood = clamp(state.mood + 3); }
    if (kind === 'touch') state.mood = clamp(state.mood + 6);
    if (kind === 'walk') { state.energy = clamp(state.energy - 3); state.mood = clamp(state.mood + 4); }
    if (kind === 'happy') state.mood = clamp(state.mood + 4);
    state.interactions++; state.action = kind === 'wake' ? 'idle' : kind;
    state.actionUntil = ['sleep', 'idle'].includes(state.action) ? 0 : now + 4500;
    event(state, titles[kind], kind, now); return state;
  }
  function focus(state, command, minutes, now) {
    tick(state, now);
    if (command === 'start' && !state.focusDeadline && !state.focusRemaining) {
      state.focusRemaining = Math.max(1, Math.min(120, minutes)) * 60000;
      state.focusDuration = state.focusRemaining;
      state.focusDeadline = now + state.focusRemaining; event(state, '开始专注陪伴', 'focus', now);
    } else if (command === 'pause' && state.focusDeadline) {
      const left = Math.max(0, state.focusDeadline - now);
      state.focusSeconds += Math.max(0, state.focusRemaining - left) / 1000;
      state.focusRemaining = left; state.focusDeadline = 0;
    } else if (command === 'resume' && !state.focusDeadline && state.focusRemaining > 0) {
      state.focusDeadline = now + state.focusRemaining;
    } else if (command === 'cancel') {
      if (state.focusDeadline) focus(state, 'pause', minutes, now);
      state.focusRemaining = 0;
    }
    return state;
  }
  function snapshot(state, now) {
    tick(state, now);
    return { ...state, focusRunning: state.focusDeadline > 0,
      focusRemaining: state.focusDeadline ? Math.max(0, state.focusDeadline - now) : state.focusRemaining };
  }
  return { create, tick, interact, focus, snapshot };
});
