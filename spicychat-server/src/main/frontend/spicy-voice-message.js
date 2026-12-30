// The player of a voice message: a play button, and the loudness of the message as bars that fill while it plays. They are a slider to go to a place in it.
// The audio is loaded as a whole when the message comes into view: the browsers of an iPhone play a link only from a server that can send parts of a file.
const BARS = 36;

const clock = seconds => {
  const whole = Math.round(Math.max(0, seconds));
  return Math.floor(whole / 60) + ':' + String(whole % 60).padStart(2, '0');
};

/** How loud each part is, from 0 to 1 for the loudest. */
function loudness(samples, bars) {
  const parts = [];
  for (let bar = 0; bar < bars; bar++) {
    const from = Math.floor(bar * samples.length / bars);
    const to = Math.floor((bar + 1) * samples.length / bars);
    let sum = 0;
    for (let i = from; i < to; i++) sum += samples[i] * samples[i];
    parts.push(to > from ? Math.sqrt(sum / (to - from)) : 0);
  }
  const most = Math.max(...parts);
  return parts.map(part => most > 0 ? part / most : 0);
}

window.spicyVoiceMessage = host => {
  if (host.voice) return;
  const label = name => host.getAttribute('data-' + name);
  const audio = document.createElement('audio');
  const button = document.createElement('button');
  button.type = 'button';
  button.className = 'spicy-voice-play';
  button.disabled = true;
  const wave = document.createElement('div');
  wave.className = 'spicy-voice-wave';
  wave.tabIndex = 0;
  for (const [name, value] of Object.entries({role: 'slider', 'aria-label': label('position'), 'aria-valuemin': 0})) wave.setAttribute(name, value);
  const bars = Array.from({length: BARS}, () => wave.appendChild(document.createElement('span')));
  const time = document.createElement('span');
  time.className = 'spicy-voice-time';
  host.append(audio, button, wave, time);
  host.voice = audio;
  let length = 0;

  const show = () => {
    const at = audio.currentTime;
    const begun = !audio.paused || at > 0 && !audio.ended;
    const reached = begun && length ? at / length * BARS : 0;
    bars.forEach((bar, index) => bar.classList.toggle('played', index < reached));
    time.textContent = clock(begun ? at : length);
    wave.setAttribute('aria-valuemax', Math.round(length));
    wave.setAttribute('aria-valuenow', Math.round(begun ? at : 0));
    wave.setAttribute('aria-valuetext', clock(begun ? at : 0));
    button.classList.toggle('playing', !audio.paused);
    button.setAttribute('aria-label', label(audio.paused ? 'play' : 'pause'));
  };
  const run = () => {
    show();
    if (!audio.paused && host.isConnected) requestAnimationFrame(run);
  };
  const go = seconds => {
    if (!length) return;
    audio.currentTime = Math.min(Math.max(0, seconds), length - 0.05);
    show();
  };
  const goTo = event => {
    const box = wave.getBoundingClientRect();
    go((event.clientX - box.left) / box.width * length);
  };

  audio.onplay = () => {
    document.querySelectorAll('audio').forEach(other => other !== audio && other.pause());
    run();
  };
  audio.onpause = audio.onended = audio.onseeked = show;
  audio.onloadedmetadata = () => {
    if (Number.isFinite(audio.duration)) length = audio.duration;
    show();
  };
  button.onclick = () => audio.paused ? audio.play().catch(e => console.warn('A voice message could not be played', e)) : audio.pause();
  wave.onpointerdown = event => {
    wave.setPointerCapture(event.pointerId);
    goTo(event);
  };
  wave.onpointermove = event => wave.hasPointerCapture(event.pointerId) && goTo(event);
  wave.onkeydown = event => {
    const to = {ArrowLeft: audio.currentTime - 2, ArrowDown: audio.currentTime - 2, ArrowRight: audio.currentTime + 2, ArrowUp: audio.currentTime + 2, Home: 0, End: length}[event.key];
    if (to === undefined) return;
    event.preventDefault();
    go(to);
  };

  const load = async () => {
    const answer = await fetch(label('src'));
    if (!answer.ok) throw new Error('The server answered ' + answer.status);
    const file = await answer.blob();
    audio.src = URL.createObjectURL(file);
    button.disabled = false;
    // the bars need few samples
    const sound = await new OfflineAudioContext(1, 1, 8000).decodeAudioData(await file.arrayBuffer());
    if (!length) length = sound.duration;
    loudness(sound.getChannelData(0), BARS).forEach((loud, index) => bars[index].style.setProperty('--loud', loud.toFixed(3)));
    wave.classList.add('known');
    show();
  };
  show();
  new IntersectionObserver((seen, observer) => {
    if (seen.some(one => one.isIntersecting)) {
      observer.disconnect();
      load().catch(e => console.warn('A voice message could not be loaded', e));
    }
  }).observe(host);
};
