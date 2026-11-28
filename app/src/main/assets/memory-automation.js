(() => {
  'use strict';
  const memoryPanel = document.getElementById('memory-panel');
  const memoryBody = memoryPanel?.querySelector(':scope > .settings-body');
  if (!memoryBody) return;
  const panel = document.createElement('section');
  panel.id = 'memory-automation';
  panel.className = 'memory-automation';
  const heading = document.createElement('h3');
  heading.textContent = '事件追踪与每日记录';
  const body = document.createElement('div');
  panel.append(heading, body);
  memoryBody.insertBefore(panel, memoryBody.querySelector('.memory-review-panel'));
  const native = window.Native;
  const status = document.createElement('p');
  status.setAttribute('role', 'status');
  const form = document.createElement('form');
  const fields = {};
  function field(name, label, type, value, parent = form) {
    const row = document.createElement('label');
    row.style.cssText = 'display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin:12px 0';
    const caption = document.createElement('span');
    caption.textContent = label;
    const input = document.createElement('input');
    input.type = type;
    input.name = name;
    if (type === 'checkbox') input.checked = Boolean(value);
    else input.value = value ?? '';
    if (type === 'number') input.min = '0';
    input.style.maxWidth = '100%';
    row.append(caption, input);
    parent.append(row);
    fields[name] = input;
    return input;
  }
  function button(label, action, parent = body) {
    const node = document.createElement('button');
    node.type = 'button';
    node.className = 'text-button';
    node.textContent = label;
    node.addEventListener('click', action);
    parent.append(node);
    return node;
  }
  function showError(error) { status.textContent = error?.message || String(error); }
  function snapshot() {
    if (!native?.memoryAutomationSnapshot) throw new Error('请在安卓版本中配置');
    const state = JSON.parse(native.memoryAutomationSnapshot());
    if (state.error) throw new Error(state.error);
    return state;
  }
  function command(value) {
    const error = native.memoryAutomationCommand(JSON.stringify(value));
    if (error) throw new Error(error);
  }
  body.append(status, form);
  for (const [name, label] of [
    ['search', '事件追踪'],
    ['notify', '进展提醒'], ['briefing', '每日简报']
  ]) field(name, label, 'checkbox', false);
  const save = document.createElement('button');
  save.type = 'submit';
  save.className = 'small-primary';
  save.textContent = '保存设置';
  form.append(save);
  form.addEventListener('submit', event => {
    event.preventDefault();
    try {
      const value = {operation: 'configure'};
      for (const [name, input] of Object.entries(fields)) {
        value[name] = input.type === 'checkbox' ? input.checked : input.type === 'number' ? Number(input.value) : input.value;
      }
      if (value.notify) value.channel = 'notification';
      command(value);
      refreshLists();
      status.textContent = '设置已保存';
    } catch (error) { showError(error); }
  });
  const eventForm = document.createElement('form');
  const eventTitle = document.createElement('h3');
  eventTitle.textContent = '关注的事件';
  body.append(eventTitle, eventForm);
  function eventInput(label, type = 'text') {
    const row = document.createElement('label');
    row.style.cssText = 'display:block;margin:12px 0';
    row.textContent = label;
    const input = document.createElement('input');
    input.type = type;
    input.style.cssText = 'display:block;width:100%;box-sizing:border-box';
    row.append(input);
    eventForm.append(row);
    return input;
  }
  const query = eventInput('公开事件或关键词');
  query.maxLength = 100;
  let editingEvent = null;
  function eventKind(text) {
    if (/政策|法规|法律|条例/.test(text)) return 'policy';
    if (/版本|软件|产品|发布|更新/.test(text)) return 'product';
    if (/行业|趋势/.test(text)) return 'industry';
    if (/突发|地震|台风|紧急/.test(text)) return 'breaking';
    return 'news';
  }
  const add = document.createElement('button');
  add.className = 'small-primary'; add.textContent = '开始联网追踪';
  eventForm.append(add);
  eventForm.addEventListener('submit', event => {
    event.preventDefault();
    try {
      const text = query.value.trim();
      if (!text) throw new Error('请填写公开事件或关键词');
      command({operation: 'add', title: editingEvent ? editingEvent.title : text,
        query: text, kind: editingEvent ? editingEvent.kind : eventKind(text),
        priority: editingEvent ? editingEvent.priority : (fields.briefing.checked ? 2 : 1),
        intervalMinutes: editingEvent ? editingEvent.intervalMinutes || 0 : 0});
      editingEvent = null;
      query.value = '';
      add.textContent = '开始联网追踪';
      refreshLists();
      status.textContent = snapshot().config.search ? '追踪已启用' : '事件已保存，开启事件追踪后自动查询';
    } catch (error) { showError(error); }
  });
  const lists = document.createElement('div');
  body.append(lists);
  function sources(parent, values) {
    for (const source of values || []) {
      try {
        const url = new URL(source.url);
        if (!['https:', 'http:'].includes(url.protocol)) continue;
        const link = document.createElement('a');
        link.href = url.href;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        link.textContent = source.title || url.hostname;
        link.style.cssText = 'display:block;margin:8px 0;overflow-wrap:anywhere';
        parent.append(link);
      } catch (_) { /* Unreadable source links remain available in the export. */ }
    }
  }
  function refreshLists() {
    try {
      const state = snapshot();
      lists.replaceChildren();
      const usage = state.usage || {};
      status.textContent = '今日自动查询 ' + (usage.queries || 0) + ' 次';
      for (const event of Object.values(state.events || {})) {
        const row = document.createElement('details');
        const summary = document.createElement('summary');
        const labels = {candidate: '待确认', active: '追踪中', paused: '已暂停', archived: '已归档', dormant: '休眠', 'retry-paused': '重试暂停'};
        summary.textContent = event.title + ' · ' + (labels[event.status] || event.status);
        row.append(summary);
        const text = document.createElement('p');
        text.textContent = (event.summary || '') + (event.lastError ? '\n' + event.lastError : '') +
          (event.lastCheckedAt ? '\n最近查询 ' + new Date(event.lastCheckedAt).toLocaleString() : '');
        row.append(text);
        sources(row, event.sources);
        button('修改', () => {
          editingEvent = event;
          query.value = event.query || event.title;
          add.textContent = '保存追踪';
          eventForm.scrollIntoView({behavior: 'smooth'});
        }, row);
        for (const [action, label] of [['check', '立即检查'], [event.status === 'active' ? 'pause' : 'resume', event.status === 'active' ? '暂停' : '恢复'], ['delete', '删除']]) {
          if (event.status === 'candidate' && action !== 'delete') continue;
          button(label, () => {
            try {
              command({operation: action, id: event.id});
              if (action === 'delete' && editingEvent && editingEvent.id === event.id) {
                editingEvent = null;
                query.value = '';
                add.textContent = '开始联网追踪';
              }
              refreshLists();
            } catch (error) { showError(error); }
          }, row);
        }
        if (event.timeline?.length) {
          const history = document.createElement('details');
          const caption = document.createElement('summary');
          caption.textContent = '历史进展';
          history.append(caption);
          for (const entry of event.timeline) {
            const text = document.createElement('p');
            text.textContent = (entry.eventAt || '') + ' ' + (entry.summary || '');
            history.append(text);
            sources(history, entry.sources);
          }
          row.append(history);
        }
        lists.append(row);
      }
      for (const day of Object.values(state.days || {}).sort((a, b) => b.date.localeCompare(a.date))) {
        const row = document.createElement('details');
        const summary = document.createElement('summary');
        summary.textContent = day.date + ' · ' + (day.status === 'open' ? '当日记录' : '已整理');
        const dayText = window.document.createElement('pre');
        dayText.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere';
        dayText.textContent = [...(day.facts || []).map(fact => fact.text), ...(day.topics || []).map(topic => '话题 ' + topic.title)].join('\n');
        const editor = window.document.createElement('textarea');
        editor.value = day.notes || '';
        editor.setAttribute('aria-label', day.date + '每日笔记');
        editor.style.cssText = 'width:100%;min-height:120px;box-sizing:border-box';
        row.append(summary, dayText, editor);
        button('保存每日笔记', () => {
          try { command({operation: 'dayEdit', date: day.date, notes: editor.value}); status.textContent = '每日笔记已保存'; }
          catch (error) { showError(error); }
        }, row);
        button('删除当日记录', () => {
          try { command({operation: 'dayDelete', date: day.date}); refreshLists(); } catch (error) { showError(error); }
        }, row);
        lists.append(row);
      }
    } catch (error) { showError(error); }
  }
  button('刷新记录', refreshLists);
  button('导出自动记忆与追踪记录', () => {
    try {
      if (!native || !native.memoryAutomationExport) {
        status.textContent = '请在安卓版本中导出';
        return;
      }
      native.memoryAutomationExport();
    } catch (error) { showError(error); }
  });
  memoryPanel.addEventListener('toggle', () => {
    if (!memoryPanel.open) return;
    try {
      const c = snapshot().config;
      for (const [name, input] of Object.entries(fields)) {
        input.checked = Boolean(c[name]);
      }
      refreshLists();
    } catch (error) { showError(error); }
  });
})();
