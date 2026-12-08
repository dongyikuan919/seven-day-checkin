const scroller = document.querySelector('#day-scroller');
const list = document.querySelector('#day-list');
const swipeHint = document.querySelector('#swipe-hint');
const currentDate = document.querySelector('#current-date');
const message = document.querySelector('#message');
const signButton = document.querySelector('#sign-button');
const retryButton = document.querySelector('#retry-button');
const dialog = document.querySelector('#make-up-dialog');
const dialogDate = document.querySelector('#dialog-date');

const statuses = {
  SIGNED: ['signed', '✓', '已签到'],
  MADE_UP: ['made-up', '✓', '已补签'],
  CAN_MAKE_UP: ['can-make-up', '+', '可补签'],
  CAN_SIGN: ['can-sign', '·', '待签到'],
  UPCOMING: ['upcoming', '–', '未开始']
};
const dayFormat = new Intl.DateTimeFormat('zh-CN', {
  month: 'long', day: 'numeric', weekday: 'long', timeZone: 'UTC'
});
const fullDate = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC'
});

let state;
let refreshRequest;
let submitting = false;
let selectedDate;

function announce(text, error = false) {
  message.textContent = text;
  message.classList.toggle('is-error', error);
}

function show(data) {
  const dateChanged = state?.today !== data.today;
  const restoreFocus = list.contains(document.activeElement) || document.activeElement === signButton;
  const scrollLeft = scroller.scrollLeft;
  state = data;
  currentDate.textContent = dayFormat.format(new Date(data.today));
  currentDate.dateTime = data.today;
  currentDate.hidden = false;

  list.replaceChildren(...data.days.map(day => {
    const [style, symbol, label] = statuses[day.status];
    const item = document.createElement('li');
    const card = document.createElement(day.status === 'CAN_MAKE_UP' ? 'button' : 'div');
    const today = day.date === data.today;
    card.className = `day-card ${style}`;
    if (today) {
      card.classList.add('today');
      card.setAttribute('aria-current', 'date');
    }
    if (day.status === 'CAN_MAKE_UP') {
      card.type = 'button';
      card.setAttribute('aria-label', `补签 ${fullDate.format(new Date(day.date))}`);
      card.addEventListener('click', () => {
        selectedDate = day.date;
        dialogDate.textContent = `补签 ${fullDate.format(new Date(day.date))} 的签到记录？`;
        dialog.returnValue = 'cancel';
        dialog.showModal();
      });
    }

    const date = document.createElement('time');
    date.className = 'day-date';
    date.dateTime = day.date;
    date.textContent = today ? '今天' : day.date.slice(5).replace('-', '.');
    const icon = document.createElement('span');
    icon.className = 'day-icon';
    icon.setAttribute('aria-hidden', 'true');
    icon.textContent = symbol;
    const status = document.createElement('span');
    status.className = 'day-status';
    status.textContent = label;
    card.append(date, icon, status);
    item.append(card);
    return item;
  }));

  signButton.disabled = !data.days.some(day => day.status === 'CAN_SIGN');
  signButton.textContent = signButton.disabled ? '今日已签到' : '立即签到';
  signButton.hidden = false;
  scroller.hidden = false;
  swipeHint.hidden = false;
  const today = list.querySelector('.today');
  scroller.scrollLeft = dateChanged ? today.offsetLeft - scroller.offsetLeft - (scroller.clientWidth - today.offsetWidth) / 2 : scrollLeft;
  if (restoreFocus) scroller.focus({ preventScroll: true });
}

async function getState(action, date) {
  const options = { cache: 'no-store' };
  if (action) {
    options.method = 'POST';
    options.headers = { 'Content-Type': 'application/json' };
    options.body = JSON.stringify({ date });
  }
  const response = await fetch(`api/check-in${action ? `/${action}` : ''}`, options);
  if (!response.ok) {
    const error = new Error('加载或提交签到失败');
    error.status = response.status;
    throw error;
  }
  return response.json();
}

async function refresh(interactive = false) {
  if (submitting || refreshRequest || dialog.open) return;
  const firstLoad = !state;
  refreshRequest = getState();
  try {
    const data = await refreshRequest;
    if (JSON.stringify(data) !== JSON.stringify(state)) show(data);
    if (interactive || firstLoad) announce('');
    retryButton.hidden = true;
  } catch {
    if (interactive || !state) {
      retryButton.hidden = false;
      announce('签到记录加载失败，请重试。', true);
    }
  } finally {
    refreshRequest = undefined;
  }
}

async function submit(action, date) {
  if (submitting) return;
  submitting = true;
  announce(action === 'sign' ? '正在签到…' : '正在补签…');
  try {
    if (refreshRequest) await refreshRequest.catch(() => {});
    show(await getState(action, date));
    retryButton.hidden = true;
    announce(action === 'sign' ? '今天签到成功。' : `${fullDate.format(new Date(date))}补签成功。`);
  } catch (error) {
    if (error.status === 409) {
      announce('签到日期已更新，请重新选择。', true);
    } else {
      announce('这次提交未能确认，请查看最新的签到记录。', true);
    }
    retryButton.hidden = false;
  } finally {
    submitting = false;
  }
  if (!retryButton.hidden) await refresh();
}

signButton.addEventListener('click', () => submit('sign', state.today));
retryButton.addEventListener('click', () => refresh(true));
dialog.addEventListener('close', () => {
  if (dialog.returnValue === 'confirm') submit('make-up', selectedDate);
});
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) refresh();
});
setInterval(() => {
  if (!document.hidden) refresh();
}, 60_000);
refresh(true);
