(() => {
  'use strict';
  const native = window.Native;
  const panel = document.getElementById('persona-panel');
  if (!panel || !native?.personaSnapshot || !native?.personaCommand) return;
  const form = document.getElementById('persona-form');
  const base = document.getElementById('ai-persona');
  base.parentElement.firstChild.textContent = '身份与背景';
  base.rows = 4;
  form.classList.add('persona-editor');
  const saveButton = form.querySelector('button[type=submit]');
  const actions = document.createElement('div');
  actions.className = 'persona-actions';
  form.append(actions);
  actions.append(saveButton);
  saveButton.className = 'persona-button persona-button-primary';
  const editState = document.createElement('span');
  editState.className = 'persona-edit-state';
  editState.textContent = '已保存';
  actions.before(editState);
  const keys = ['base', 'address', 'tone', 'style', 'personality', 'relationship', 'voice', 'other'];
  const labels = {address:'称呼与自称', tone:'语气', style:'回复风格', personality:'性格与态度', relationship:'相处方式', voice:'声音约定', other:'其他约定'};
  const fields = {base};
  const cards = [];
  const groups = [
    ['角色身份', ['base']], ['称呼与自称', ['address']], ['交流风格', ['tone', 'style']],
    ['性格与相处', ['personality', 'relationship']], ['声音约定', ['voice']], ['其他约定', ['other']]
  ];
  for (const [title, members] of groups) {
    const group = document.createElement('details');
    group.className = 'persona-section';
    group.open = members.includes('base');
    const heading = document.createElement('summary');
    const headingText = document.createElement('span');
    headingText.textContent = title;
    const badge = document.createElement('span');
    badge.className = 'persona-section-state';
    heading.append(headingText, badge);
    group.append(heading);
    cards.push({group, members, badge});
    for (const key of members) {
      if (key === 'base') { group.append(base.parentElement); continue; }
      const label = document.createElement('label');
      label.textContent = labels[key];
      const input = document.createElement('textarea');
      input.rows = 3;
      input.maxLength = 8000;
      input.id = 'persona-' + key;
      input.placeholder = '可留空，助手可根据明确约定自动更新';
      label.append(input);
      group.append(label);
      fields[key] = input;
    }
    form.insertBefore(group, editState);
  }
  function currentSections(state) {
    return Object.fromEntries(keys.map(key => [key, state.sections?.[key] || '']));
  }
  let revision = 0;
  let saved = '';
  let dirty = false;
  const status = document.createElement('p');
  status.setAttribute('role', 'status');
  status.className = 'persona-status';
  const section = panel.querySelector('.settings-body');
  section.prepend(status);
  const controls = document.createElement('div');
  controls.className = 'persona-controls';
  const controlsRow = document.createElement('div');
  controlsRow.className = 'persona-controls-row';
  const autoLabel = document.createElement('label');
  autoLabel.className = 'checkbox-setting';
  const enabled = document.createElement('input');
  enabled.type = 'checkbox';
  autoLabel.append(enabled, '允许助手主动调整人设');
  const cycleLabel = document.createElement('label');
  cycleLabel.textContent = '评估周期';
  const interval = document.createElement('select');
  for (const hours of [1, 3, 6, 12, 24, 48, 168]) {
    const option = document.createElement('option');
    option.value = String(hours);
    option.textContent = hours < 24 ? hours + '小时' : hours / 24 + '天';
    interval.append(option);
  }
  cycleLabel.append(interval);
  controlsRow.append(autoLabel, cycleLabel);
  controls.append(controlsRow);
  section.insertBefore(controls, form);
  const options = document.createElement('details');
  const summary = document.createElement('summary');
  summary.textContent = '参考资料（发送给日常模型）';
  options.append(summary);
  const observationFields = {};
  for (const [key, labelText] of [
    ['useUsage', '应用使用统计'],
    ['useAlarms', '本应用与下次系统闹铃'],
    ['useScreen', '已授权的当前屏幕']
  ]) {
    const label = document.createElement('label');
    label.className = 'checkbox-setting';
    const input = document.createElement('input');
    input.type = 'checkbox';
    label.append(input, labelText);
    options.append(label);
    observationFields[key] = input;
  }
  options.className = 'persona-options';
  controls.append(options);
  const permissionStatus = document.createElement('p');
  permissionStatus.setAttribute('role', 'status');
  options.append(permissionStatus);
  function button(parent, text, action) {
    const node = document.createElement('button');
    node.type = 'button';
    node.className = 'persona-button';
    node.textContent = text;
    node.addEventListener('click', action);
    parent.append(node);
    return node;
  }
  function command(value) {
    const error = native.personaCommand(JSON.stringify(value));
    if (error) throw new Error(error);
  }
  button(options, '授权应用使用记录', () => native.personaUsagePermission());
  button(options, '授权屏幕共享', () => native.screenShare(true));
  function configure() {
    try {
      const value = {operation: 'configure', enabled: enabled.checked, intervalHours: Number(interval.value)};
      for (const [key, input] of Object.entries(observationFields)) value[key] = input.checked;
      command(value);
      load();
    } catch (error) { status.textContent = error.message || String(error); }
  }
  enabled.addEventListener('change', configure);
  interval.addEventListener('change', configure);
  Object.values(observationFields).forEach(input => input.addEventListener('change', configure));
  const tools = document.createElement('div');
  tools.className = 'persona-toolbar';
  controlsRow.after(tools);
  const evaluateButton = button(tools, '现在评估', () => {
    if (dirty) { status.textContent = '请先保存或撤销当前修改，再评估'; return; }
    try { command({operation: 'evaluate'}); status.textContent = '已排队，空闲时评估'; }
    catch (error) { status.textContent = error.message || String(error); }
  });
  button(tools, '按板块整理', () => {
    if (dirty) { status.textContent = '请先保存或撤销当前修改，再整理'; return; }
    try { command({operation: 'organize', expectedRevision: revision}); load(); window.refresh?.(); }
    catch (error) { status.textContent = error.message || String(error); }
  });
  const discard = button(actions, '撤销修改', () => { dirty = false; load(); });
  discard.disabled = true;
  const reload = button(actions, '载入最新内容', () => { dirty = false; load(); });
  reload.hidden = true;
  function updateEditor() {
    for (const {group, members, badge} of cards) {
      const filled = members.some(key => fields[key].value.trim());
      badge.textContent = filled ? '已设置' : '未设置';
      group.classList.toggle('has-content', filled);
    }
    editState.textContent = dirty ? '有未保存的修改' : '已保存';
    saveButton.disabled = !dirty;
    discard.disabled = !dirty;
  }
  Object.values(fields).forEach(input => input.addEventListener('input', () => {
    dirty = JSON.stringify(Object.fromEntries(keys.map(key => [key, fields[key].value]))) !== saved;
    updateEditor();
  }));
  window.personaEditorSave = () => {
    try {
      command({operation: 'save', sections: Object.fromEntries(keys.map(key => [key, fields[key].value])), expectedRevision: revision});
      dirty = false;
      load();
      status.textContent = '人设已保存';
      window.refresh?.();
    } catch (error) { status.textContent = error.message || String(error); }
  };
  const versions = document.createElement('details');
  versions.className = 'persona-history';
  const versionsHeading = document.createElement('summary');
  versionsHeading.textContent = '人设版本与修改记录';
  const history = document.createElement('div');
  versions.append(versionsHeading, history);
  section.append(versions);
  let historySignature = '';
  function load() {
    if (!panel.open) return;
    try {
      const state = JSON.parse(native.personaSnapshot());
      if (state.error) throw new Error(state.error);
      enabled.checked = state.enabled;
      interval.value = String(state.intervalHours);
      for (const [key, input] of Object.entries(observationFields)) input.checked = Boolean(state[key]);
      const permissions = state.permissions || {};
      permissionStatus.textContent = '使用记录' + (permissions.usage ? '已授权' : '未授权') + ' · 屏幕共享' +
        (permissions.screen ? '已授权' : '未授权') + (permissions.vision === false ? ' · 日常模型未开启图片输入' : '');
      if (!dirty) {
        const sections = currentSections(state);
        for (const key of keys) { fields[key].value = sections[key]; fields[key].dataset.saved = sections[key]; }
        revision = state.revision;
        saved = JSON.stringify(sections);
      }
      if (dirty && saved === JSON.stringify(currentSections(state))) revision = state.revision;
      reload.hidden = !dirty || revision === state.revision;
      updateEditor();
      evaluateButton.disabled = Boolean(state.running);
      evaluateButton.textContent = state.running ? '正在评估…' : '现在评估';
      status.textContent = state.running ? '正在评估人设' : (state.status || '将结合新增聊天和长期记忆定期评估') +
        (state.nextAt ? ' · 下次检查 ' + new Date(state.nextAt).toLocaleString('zh-CN', {hour12: false}) : '');
      const signature = JSON.stringify([state.versions, state.logs]);
      if (signature === historySignature) return;
      historySignature = signature;
      history.replaceChildren();
      for (const version of [...(state.versions || [])].reverse()) {
        const row = document.createElement('details');
        const title = document.createElement('summary');
        const kinds = {initial: '初始', automatic: '自动调整', manual: '手动修改', restore: '恢复', organize: '分类整理'};
        title.textContent = '版本 ' + version.version + ' · ' + (kinds[version.source] || version.source) +
          ' · ' + new Date(version.at).toLocaleString('zh-CN', {hour12: false});
        const reason = document.createElement('p');
        reason.textContent = version.reason;
        row.append(title, reason);
        for (const change of version.changes || []) {
          const diff = document.createElement('pre');
          diff.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere';
          diff.textContent = change.label + '\n修改前\n' + change.before + '\n修改后\n' + change.after;
          row.append(diff);
        }
        if (!(version.changes || []).length) {
          const text = document.createElement('pre');
          text.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere';
          text.textContent = version.sections.base;
          row.append(text);
        }
        if (version.evidence?.length) {
          const proof = document.createElement('p');
          proof.textContent = '修改依据 ' + version.evidence.map(item => item.quote).join('；');
          row.append(proof);
        }
        button(row, '恢复此版本', () => {
          try { command({operation: 'restore', version: version.version}); dirty = false; load(); window.refresh?.(); }
          catch (error) { status.textContent = error.message || String(error); }
        });
        history.append(row);
      }
      const logs = document.createElement('details');
      const label = document.createElement('summary');
      label.textContent = '评估记录';
      logs.append(label);
      for (const entry of [...(state.logs || [])].reverse()) {
        const line = document.createElement('p');
        line.textContent = new Date(entry.at).toLocaleString('zh-CN', {hour12: false}) + ' · ' + entry.reason;
        logs.append(line);
      }
      history.append(logs);
    } catch (error) { status.textContent = error.message || String(error); }
  }
  panel.addEventListener('toggle', load);
  window.addEventListener('focus', load);
  setInterval(() => { if (panel.open) load(); }, 10000);
  load();
})();
