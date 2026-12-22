// Mock-up only: sample data and simple rendering. The real app is Kotlin.
const PATHS = {
  home: 'M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z', list: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
  bill: 'M4 5h16v16H4zM4 10h16M8 3v4M16 3v4', chart: 'M4 20V10M10 20V4M16 20v-7M21 20H3',
  more: 'M4 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0M11 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0M18 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0',
  plus: 'M12 5v14M5 12h14', eye: 'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6',
  off: 'M4 4l16 16M9.500 5.400A10 10 0 0 1 12 5c6 0 10 7 10 7a18 18 0 0 1-3 3.600M6 7.500A17 17 0 0 0 2 12s4 7 10 7a10 10 0 0 0 4.500-1',
  close: 'M6 6l12 12M18 6L6 18', back: 'M15 5l-7 7 7 7', next: 'M9 5l7 7-7 7', del: 'M9 5h12v14H9l-6-7zM12 9l5 6M17 9l-5 6', find: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14M16 16l5 5',
  Food: 'M3 11h18a9 9 0 0 1-18 0zM8 7V4M12 7V3M16 7V4', Transport: 'M5 4h14v13H5zM5 11h14M8 17v3M16 17v3',
  Groceries: 'M3 4h3l2 11h10l2-8H7M9 20h.01M17 20h.01', Transfer: 'M4 8h15l-4-4M20 16H5l4 4', Bills: 'M13 2L5 14h6l-1 8 8-12h-6z',
  Shopping: 'M5 8h14l1 13H4zM9 8a3 3 0 0 1 6 0', Health: 'M12 21S3 15 3 9a5 5 0 0 1 9-3 5 5 0 0 1 9 3c0 6-9 12-9 12z',
  Fun: 'M3 7h18v4a2 2 0 0 0 0 4v3H3v-3a2 2 0 0 0 0-4zM14 7v11', Salary: 'M12 3v13M6 11l6 6 6-6M4 21h16',
};
const icon = (n) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="${PATHS[n]}"/></svg>`;
const E = (name, cat, wallet, amount, day) => ({ name, cat, wallet, amount, day });
const TODAY = 23;
const SAMPLE = {
  hide: false, undo: null, query: '', kind: 'All', pick: null, detail: false, month: 5,
  add: { type: 'Expense', digits: '145', cat: 'Food', wallet: 0 },
  lock: true, showWidget: false, update: true,
  wallets: [['Cash', 2450], ['Bank', 18320.5], ['E-wallet', 1275], ['Savings', 32500]],
  bills: [
    { name: 'Electricity', amount: 2140, due: '21 Dec', text: '2 days overdue', late: true },
    { name: 'Internet', amount: 1699, due: '26 Dec', text: 'Due in 3 days' },
    { name: 'Water', amount: 380, due: '29 Dec', text: 'Due in 6 days' },
    { name: 'Rent', amount: 5000, due: '5 Jan', text: 'Due in 13 days', later: true }],
  entries: [
    E('Lunch', 'Food', 'Cash', -145, 23), E('Jeepney', 'Transport', 'Cash', -26, 23),
    E('Weekly groceries', 'Groceries', 'Bank', -1284.75, 22), E('Bank to Savings', 'Transfer', 'Savings', 2000, 22),
    E('Coffee', 'Food', 'Cash', -120, 21), E('Dinner', 'Food', 'Cash', -330, 20), E('Family dinner', 'Food', 'Bank', -1760, 19),
    E('Birthday treat', 'Food', 'E-wallet', -1250, 16), E('Salary', 'Salary', 'Bank', 14000, 15), E('Shirt', 'Shopping', 'E-wallet', -520, 15),
    E('Cinema', 'Fun', 'E-wallet', -600, 14), E('Pizza', 'Food', 'E-wallet', -520, 13), E('Transport card', 'Transport', 'Cash', -500, 12),
    E('Shoes', 'Shopping', 'Bank', -2600, 10), E('Lunch', 'Food', 'Cash', -225, 8), E('Market', 'Groceries', 'Cash', -976, 6),
    E('Taxi', 'Transport', 'Cash', -344, 5), E('Phone plan', 'Bills', 'Bank', -1200, 3), E('Medicine', 'Health', 'Cash', -500, 2), E('Salary', 'Salary', 'Bank', 14000, 1)],
};
const PAST = [['Jul', 26500, 21480], ['Aug', 26500, 24110], ['Sep', 28000, 19350], ['Oct', 28000, 23640], ['Nov', 28000, 20915]];
const NOV_SAME_DAY = 14820;
const LIMITS = { Food: 5000, Shopping: 3000 };
const CATS = ['Food', 'Transport', 'Groceries', 'Shopping', 'Bills', 'Health', 'Fun'];

const sum = (a) => a.reduce((x, y) => x + y, 0);
const money = (s, v) => (s.hide ? '₱ ••••' : '₱' + v.toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 }));
const esc = (t) => t.replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
const isTransfer = (e) => e.cat === 'Transfer';
const spent = (s) => -sum(s.entries.filter((e) => e.amount < 0).map((e) => e.amount));
const earned = (s) => sum(s.entries.filter((e) => e.amount > 0 && !isTransfer(e)).map((e) => e.amount));
const byCat = (s) => CATS.map((c) => [c, -sum(s.entries.filter((e) => e.cat === c && e.amount < 0).map((e) => e.amount))]).filter((x) => x[1]).sort((a, b) => b[1] - a[1]);
const dayName = (d) => (d === TODAY ? 'Today' : d === TODAY - 1 ? 'Yesterday' : `${d} Dec`);
const signed = (s, e) => `<span class="amt ${e.amount > 0 && !isTransfer(e) ? 'in' : ''}">${s.hide || isTransfer(e) ? '' : e.amount < 0 ? '−' : '+'}${money(s, Math.abs(e.amount))}</span>`;
const rosette = `<svg class="w" viewBox="0 0 220 170" aria-hidden="true">${Array.from({ length: 18 }, (_, k) => `<ellipse cx="110" cy="85" rx="100" ry="34" transform="rotate(${k * 10} 110 85)"/>`).join('')}</svg>`;
const entryRow = (s, e, day) => { const i = s.entries.indexOf(e); return `<li><button class="item" data-act="entry" data-v="${i}">${icon(e.cat)}<span class="g"><b>${e.name}</b><small>${isTransfer(e) ? 'Transfer' : `${e.cat}, ${e.wallet}`}${day ? `, ${dayName(e.day).replace(/^[TY]/, (c) => c.toLowerCase())}` : ''}</small></span>${signed(s, e)}</button></li>`; };
const billRow = (s, b) => `<div class="item"><button class="g" style="text-align:left;min-height:48px" data-act="bill" data-v="${b.name}"><b>${b.name}</b><small>${money(s, b.amount)}</small><small class="${b.late ? 'late' : ''}">${b.text}</small></button><button class="btn" data-act="pay" data-v="${b.name}">Mark as paid</button></div>`;
const budget = (s, [name, limit]) => { const used = (byCat(s).find((c) => c[0] === name) || [0, 0])[1]; const over = used > limit; return `<div class="bud"><div><b>${name}</b><span class="${over ? 'late' : ''}">${money(s, Math.abs(limit - used))}${over ? ' over' : ' left'}</span></div><div class="track"><i class="${over ? 'over' : ''}" style="width:${Math.min(100, used / limit * 100)}%"></i></div><small class="sub">${Math.round(used / limit * 100)}% of ${money(s, limit)} used</small></div>`; };
const title = (t, right = '') => `<div class="top"><h3 class="title">${t}</h3>${right}</div>`;

const SCREENS = {
  Home: (s) => `<div class="two home"><div><div class="top"><div><span class="sub">Total balance</span><div class="total">${money(s, sum(s.wallets.map((w) => w[1])))}</div><span class="sub">${money(s, s.wallets[3][1])} of this is savings</span></div><button class="icon" data-act="hide" aria-label="${s.hide ? 'Show' : 'Hide'} amounts">${icon(s.hide ? 'off' : 'eye')}</button></div>
    <div class="notes">${s.wallets.map(([n, v], i) => `<div class="note n${i}">${rosette}<span>${n}</span><span>${money(s, v)}</span></div>`).join('')}</div>
    <div class="flow"><div><span class="sub">In this month</span><b class="in">${money(s, earned(s))}</b></div><div><span class="sub">Out this month</span><b>${money(s, spent(s))}</b></div></div></div>
    <div class="right"><section class="sec"><h4>Bills to pay</h4>${s.bills.filter((b) => !b.later).map((b) => billRow(s, b)).join('') || '<p class="sub">Nothing due in the next 7 days.</p>'}</section>
    <section class="sec"><h4>Budgets to watch</h4>${Object.entries(LIMITS).map((b) => budget(s, b)).join('')}</section>
    <section class="sec"><h4>Latest</h4><ul>${s.entries.slice(0, 5).map((e) => entryRow(s, e, true)).join('')}</ul></section></div></div>`,

  History: (s) => { const e = s.pick === null ? s.entries[0] : s.entries[s.pick] || s.entries[0];
    return `<div class="two ${s.detail ? 'detail' : ''}"><div class="list">${title('History')}<label class="search">${icon('find')}<input data-search placeholder="Search notes or categories" aria-label="Search notes or categories" value="${esc(s.query)}"></label>
    <div class="chips">${['All', 'Expense', 'Income', 'Transfer'].map((k) => `<button class="${s.kind === k ? 'on' : ''}" aria-pressed="${s.kind === k}" data-act="kind" data-v="${k}">${k}</button>`).join('')}<button>December</button><button>Wallet</button><button>Amount</button></div><div data-results>${results(s)}</div></div>
    <div class="pane"><button class="icon back" data-act="close" aria-label="Back to list">${icon('back')}</button><span class="sub">${isTransfer(e) ? 'Transfer' : e.amount < 0 ? 'Expense' : 'Income'}</span><div class="total">${money(s, Math.abs(e.amount))}</div><b>${e.name}</b><div class="sec">${[['Wallet', isTransfer(e) ? 'Bank to Savings' : e.wallet], ['Category', isTransfer(e) ? 'None' : e.cat], ['Date', `${e.day} December 2026`]].map(([a, b]) => `<div class="kv"><span>${a}</span><span>${b}</span></div>`).join('')}</div><div class="acts"><button class="btn">Edit</button><button class="btn alt" data-act="delete" data-v="${s.entries.indexOf(e)}">Delete</button></div></div></div>`; },

  Bills: (s) => { const b = s.bills.find((x) => x.name === s.pick) || s.bills[0]; const due = s.bills.filter((x) => !x.later);
    const group = (h, list) => (list.length ? `<section class="sec"><h4>${h}</h4>${list.map((x) => billRow(s, x)).join('')}</section>` : '');
    return `<div class="two ${s.detail ? 'detail' : ''}"><div class="list">${title('Bills', '<button class="btn">Add bill</button>')}<p class="sub">${money(s, sum(due.map((x) => x.amount)))} to pay before 31 Dec</p>${group('Overdue', due.filter((x) => x.late))}${group('Next 7 days', due.filter((x) => !x.late))}${group('Later', s.bills.filter((x) => x.later))}</div>
    <div class="pane">${b ? `<button class="icon back" data-act="close" aria-label="Back to list">${icon('back')}</button><span class="sub">${b.name}</span><div class="total">${money(s, b.amount)}</div><span class="sub ${b.late ? 'late' : ''}">${b.text}</span><div class="sec">${[['Due', b.due], ['Paid from', 'Bank'], ['Repeats', 'Every month'], ['Reminders', '3 days before, 1 day before and on the day, 9:00 AM'], ['Last paid', b.name === 'Rent' ? '5 Dec' : 'November']].map(([k, v]) => `<div class="kv"><span>${k}</span><span>${v}</span></div>`).join('')}</div><div class="acts"><button class="btn" data-act="pay" data-v="${b.name}">Mark as paid</button><button class="btn alt">Edit</button></div>` : 'No bills yet.'}</div></div>`; },

  Reports: (s) => { const months = [...PAST, ['Dec', earned(s), spent(s)]]; const max = Math.max(...months.flatMap((m) => [m[1], m[2]])); const cats = byCat(s); const m = months[s.month]; const less = NOV_SAME_DAY - spent(s); const top = Math.max(NOV_SAME_DAY, spent(s));
    return `${title('Reports')}<div class="two"><div><section class="sec"><div class="top"><button class="icon" aria-label="Previous month">${icon('back')}</button><h4>December 2026</h4><button class="icon" disabled style="opacity:.35" aria-label="Next month">${icon('next')}</button></div><span class="sub">Spent this month</span><div class="total">${money(s, spent(s))}</div></section>
    <section class="sec"><h4>Where it went</h4>${cats.map(([c, v]) => `<div class="hb"><span>${c}</span><i style="width:${v / cats[0][1] * 100}%"></i><b>${money(s, v)}</b></div>`).join('')}</section></div>
    <div><section class="sec"><h4>Compared with last month</h4><p>You spent ${money(s, Math.abs(less))} ${less >= 0 ? 'less' : 'more'} than by 23 November.</p><div class="hb"><span>1–23 Nov</span><i style="width:${NOV_SAME_DAY / top * 100}%;background:var(--soft)"></i><b>${money(s, NOV_SAME_DAY)}</b></div><div class="hb"><span>1–23 Dec</span><i style="width:${spent(s) / top * 100}%"></i><b>${money(s, spent(s))}</b></div></section>
    <section class="sec"><h4>In and out, last 6 months</h4><div class="key"><span>In</span><span>Out</span></div><div class="cols">${months.map((x, i) => `<button class="${i === s.month ? 'on' : ''}" data-act="month" data-v="${i}" aria-label="${x[0]}: in ${money(s, x[1])}, out ${money(s, x[2])}"><i style="height:${x[1] / max * 100}%"></i><i style="height:${x[2] / max * 100}%"></i></button>`).join('')}</div><div class="axis">${months.map((x) => `<span>${x[0]}</span>`).join('')}</div><p style="margin-top:10px"><b>${m[0]}:</b> in ${money(s, m[1])}, out ${money(s, m[2])}</p></section></div></div>`; },

  More: (s, el) => { const link = (t, d) => `<button class="item"><span class="g"><b>${t}</b><small>${d}</small></span>${icon('next')}</button>`;
    const flip = (t, d, k) => `<button class="item" role="switch" aria-checked="${s[k]}" data-act="flip" data-v="${k}"><span class="g"><b>${t}</b><small>${d}</small></span><span class="sw"></span></button>`; const dark = el.classList.contains('dark');
    return `${title('More')}${s.update ? '<div class="upd"><b>Ipon 1.1.0 is ready</b><p class="sub">New: savings goals show how much to save each month.</p><div class="acts"><button class="btn" data-act="flip" data-v="update">Update</button><button class="btn alt" data-act="flip" data-v="update">Later</button></div></div>' : ''}
    <div class="two"><div><section class="sec"><h4>Your money</h4>${link('Wallets', '4 wallets')}${link('Savings goals', 'New phone, 81% saved')}${link('Budgets', 'Food and Shopping')}${link('Repeating entries', 'Salary, on the 1st and 15th')}${link('Categories', '9 for spending, 4 for income')}</section>
    <section class="sec"><h4>Look</h4><div class="seg">${['Device', 'Light', 'Dark'].map((t) => `<button class="${(t === 'Dark') === dark && t !== 'Device' ? 'on' : ''}" data-act="theme" data-v="${t}">${t}</button>`).join('')}</div></section></div>
    <div><section class="sec"><h4>Privacy and reminders</h4>${flip('App lock', 'Fingerprint, face or device PIN', 'lock')}${flip('Show balance on widget', s.lock ? 'Hidden while app lock is on' : 'Anyone who sees your screen can read it', 'showWidget')}${link('Reminder time', '9:00 AM')}</section>
    <section class="sec"><h4>Your data</h4>${link('Back up now', 'Save a file for a new device')}${link('Restore a backup', 'Replaces what is on this device')}${link('Automatic backup', 'Every week, last saved 20 Dec')}${link('Export to spreadsheet', 'CSV for Excel or Google Sheets')}</section>
    <section class="sec"><h4>About</h4>${link('Check for updates', 'Version 1.0.0')}<button class="item late"><b>Delete all data</b></button></section></div></div>`; },
};
function results(s) {
  const q = s.query.trim().toLowerCase();
  const hits = s.entries.filter((e) => (!q || `${e.name} ${e.cat}`.toLowerCase().includes(q)) && (s.kind === 'All' || s.kind === (isTransfer(e) ? 'Transfer' : e.amount < 0 ? 'Expense' : 'Income')));
  if (!hits.length) return '<p class="sub" style="padding:20px 0">No entries match. Try another word or filter.</p>';
  const view = { ...s, entries: hits };
  const days = [...new Set(hits.map((e) => e.day))];
  return `<p class="sub">${hits.length} ${hits.length === 1 ? 'entry' : 'entries'}. In ${money(s, earned(view))}, out ${money(s, spent(view))}</p>${days.map((d) => `<div class="day">${dayName(d)}</div><ul>${hits.filter((e) => e.day === d).map((e) => entryRow(s, e)).join('')}</ul>`).join('')}`;
}
function addScreen(s) {
  const a = s.add, value = Number(a.digits || 0), [name, bal] = s.wallets[a.wallet];
  const after = a.type === 'Income' ? bal + value : bal - value;
  return `<div class="add"><div class="top"><button class="icon" data-act="go" data-v="Home" aria-label="Close">${icon('close')}</button><b>Add entry</b><span class="icon"></span></div>
  <div class="seg">${['Expense', 'Income', 'Transfer'].map((t) => `<button class="${a.type === t ? 'on' : ''}" aria-pressed="${a.type === t}" data-act="type" data-v="${t}">${t}</button>`).join('')}</div>
  <div class="big">₱${a.digits.replace(/^\d+/, (d) => Number(d).toLocaleString('en-PH')) || '0'}</div>
  <div class="form"><button class="note n${a.wallet}" data-act="wallet" aria-label="Change wallet">${rosette}<span>${a.type === 'Income' ? 'Into' : 'From'} ${name}<small>Tap to change</small></span><span style="text-align:right"><small>Balance after</small>${after < 0 ? '−' : ''}₱${Math.abs(after).toLocaleString('en-PH', { minimumFractionDigits: 2 })}</span></button>
  ${a.type === 'Transfer' ? '<p>To <b>Savings</b></p>' : `<div class="chips">${(a.type === 'Income' ? ['Salary'] : CATS.slice(0, 6)).map((c) => `<button class="${a.cat === c ? 'on' : ''}" aria-pressed="${a.cat === c}" data-act="cat" data-v="${c}">${icon(c)}${c}</button>`).join('')}</div>`}
  <div class="meta"><button>Today</button><input placeholder="Add a note" aria-label="Note"></div></div>
  <div class="pad">${['1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '0', 'del'].map((k) => `<button data-act="key" data-v="${k}" ${k === 'del' ? 'aria-label="Delete digit"' : ''}>${k === 'del' ? icon('del') : k}</button>`).join('')}</div>
  <button class="btn save" data-act="save" ${value > 0 ? '' : 'disabled'}>Save ${a.type.toLowerCase()}</button></div>`;
}
const shift = (wallets, i, by) => wallets.map((w, k) => (k === i ? [w[0], w[1] + by] : w));
const withUndo = (s, text, next) => ({ ...s, ...next, undo: { text, prev: { ...s, undo: null } } });
const walletIndex = (s, e) => s.wallets.findIndex((w) => w[0] === e.wallet);
const typeDigit = (d, k) => { if (k === 'del') return d.slice(0, -1); const n = k === '.' && !d ? '0.' : d + k; return /^\d{1,9}(\.\d{0,2})?$/.test(n) ? n : d; };
const ACT = {
  hide: (s) => ({ ...s, hide: !s.hide }), kind: (s, v) => ({ ...s, kind: v }), month: (s, v) => ({ ...s, month: +v }), flip: (s, v) => ({ ...s, [v]: !s[v] }),
  close: (s) => ({ ...s, detail: false }), bill: (s, v) => ({ ...s, pick: v, detail: true, go: 'Bills' }), entry: (s, v) => ({ ...s, pick: +v, detail: true, go: 'History' }),
  go: (s, v) => ({ ...s, go: v, detail: false, pick: null, add: v === 'Add' ? { ...s.add, digits: '' } : s.add }),
  undo: (s) => s.undo.prev,
  type: (s, v) => ({ ...s, add: { ...s.add, type: v, cat: v === 'Income' ? 'Salary' : 'Food', wallet: v === 'Transfer' && s.add.wallet === 3 ? 1 : s.add.wallet } }),
  cat: (s, v) => ({ ...s, add: { ...s.add, cat: v } }), key: (s, v) => ({ ...s, add: { ...s.add, digits: typeDigit(s.add.digits, v) } }),
  wallet: (s) => ({ ...s, add: { ...s.add, wallet: (s.add.wallet + 1) % (s.add.type === 'Transfer' ? 3 : 4) } }),
  pay: (s, v) => { const b = s.bills.find((x) => x.name === v); return withUndo(s, `${v} paid`, { detail: false, pick: null, bills: s.bills.filter((x) => x !== b), wallets: shift(s.wallets, 1, -b.amount), entries: [E(v, 'Bills', 'Bank', -b.amount, TODAY), ...s.entries] }); },
  delete: (s, v) => { const e = s.entries[v]; const base = shift(s.wallets, walletIndex(s, e), -e.amount); return withUndo(s, `${e.name} deleted`, { detail: false, pick: null, entries: s.entries.filter((x) => x !== e), wallets: isTransfer(e) ? shift(base, 1, e.amount) : base }); },
  save: (s) => { const a = s.add, v = Number(a.digits), w = s.wallets[a.wallet][0]; const out = a.type !== 'Income'; const moved = shift(s.wallets, a.wallet, out ? -v : v);
    const e = a.type === 'Transfer' ? E(`${w} to Savings`, 'Transfer', 'Savings', v, TODAY) : E(a.cat, a.cat, w, out ? -v : v, TODAY);
    return withUndo({ ...s, go: 'Home' }, `${a.type} saved`, { wallets: a.type === 'Transfer' ? shift(moved, 3, v) : moved, entries: [e, ...s.entries] }); },
};
const TABS = [['home', 'Home'], ['list', 'History'], ['bill', 'Bills'], ['chart', 'Reports'], ['more', 'More']];
function mount(el, start) {
  let s = { ...SAMPLE, go: start }, timer;
  const draw = () => {
    if (s.go === 'Add') { el.innerHTML = addScreen(s); return; }
    const nav = TABS.map(([i, n]) => `<button class="${s.go === n ? 'on' : ''}" ${s.go === n ? 'aria-current="page"' : ''} data-act="go" data-v="${n}">${icon(i)}${n}</button>`).join('');
    const fab = s.go === 'Home' || (s.go === 'History' && !s.detail) ? `<button class="fab" data-act="go" data-v="Add" aria-label="Add entry">${icon('plus')}</button>` : '';
    el.innerHTML = `<div class="app"><div class="body">${SCREENS[s.go](s, el)}</div><nav class="nav" aria-label="Main">${nav}</nav></div>${s.undo ? `<div class="snack" role="status"><span>${s.undo.text}</span><button data-act="undo">Undo</button></div>` : fab}`;
  };
  el.addEventListener('input', (ev) => { if ('search' in ev.target.dataset) { s = { ...s, query: ev.target.value }; el.querySelector('[data-results]').innerHTML = results(s); } });
  el.addEventListener('click', (ev) => {
    const b = ev.target.closest('[data-act]'); if (!b) return;
    const { act, v } = b.dataset, was = s.go, top = el.querySelector('.body')?.scrollTop || 0;
    if (act === 'theme') { if (v !== 'Device') el.classList.toggle('dark', v === 'Dark'); } else s = ACT[act](s, v);
    if (s.undo) { clearTimeout(timer); timer = setTimeout(() => { s = { ...s, undo: null }; draw(); }, 6000); }
    draw();
    const body = el.querySelector('.body'); if (body && s.go === was && !s.detail) body.scrollTop = top;
  });
  draw();
}
document.getElementById('m').innerHTML = ['Home', 'Add', 'History', 'Bills', 'Reports', 'More'].map((n) => `<section class="group" id="g-${n}"><h2>${n === 'More' ? 'More and settings' : n}</h2><div class="row">${[['phone', ''], ['phone', 'dark'], ['tablet', ''], ['tablet', 'dark']].map(([d, t]) => `<figure><div class="device ${d}"><div class="s ${t}" data-start="${n}"></div></div><figcaption>${d === 'phone' ? 'Phone' : 'Tablet'}, ${t || 'light'}</figcaption></figure>`).join('')}</div></section>`).join('');
document.querySelectorAll('.s').forEach((el) => mount(el, el.dataset.start));
