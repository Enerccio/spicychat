// <spicy-voice>: plays the pieces of a persona's voice (VoicePlayer.java) and moves the mouth of the <joi-model-viewer> beside it.
// play(number) plays the file at the attribute "piece-<number>" after the ones before, done() says that no more come, stop() ends it all.
// It fires "voice-started" when she is first heard and "voice-ended" when it is over, with the number of the last piece that is not needed any more.
// The mouth goes by the clock of the sound itself, so it can not drift from it.
import {analyze, at} from 'Frontend/generated/jar-resources/joi-lipsync.js';

class SpicyVoice extends HTMLElement {

  constructor() {
    super();
    this._reset();
    this._muted = false;
    this._last = -1;
    // a browser lets a page make sound only after the user did something on it
    this._wake = () => this._context && this._context.state === 'suspended' && this._context.resume();
  }

  connectedCallback() {
    document.addEventListener('pointerdown', this._wake);
    document.addEventListener('keydown', this._wake);
  }

  disconnectedCallback() {
    document.removeEventListener('pointerdown', this._wake);
    document.removeEventListener('keydown', this._wake);
    this._silence();
    if (this._context) {
      this._context.close();
      this._context = null;
    }
  }

  _reset() {
    this._run = (this._run || 0) + 1;
    this._queue = Promise.resolve();
    this._loading = 0;
    this._parts = [];
    this._until = 0;
    this._done = false;
    this._heard = false;
  }

  _audio() {
    if (!this._context) {
      this._context = new (window.AudioContext || window.webkitAudioContext)();
      this._gain = this._context.createGain();
      this._gain.gain.value = this._muted ? 0 : 1;
      this._gain.connect(this._context.destination);
    }
    this._wake();
    return this._context;
  }

  play(number) {
    const url = this.getAttribute('piece-' + number);
    const context = this._audio();
    const run = this._run;
    this._last = number;
    this._done = false;
    this._loading++;
    const loaded = fetch(url)
      .then(response => response.ok ? response.arrayBuffer() : Promise.reject(new Error('HTTP ' + response.status)))
      .then(bytes => context.decodeAudioData(bytes));
    // in their order, whichever is there first; one that can not be played is left out
    this._queue = this._queue.then(() => loaded).then(buffer => {
      if (run === this._run) {
        this._schedule(buffer);
      }
    }).catch(error => console.warn('spicy-voice: piece ' + number + ' was not played', error)).then(() => {
      if (run === this._run) {
        this._loading--;
      }
    });
    this._loop();
  }

  _schedule(buffer) {
    const context = this._context;
    const channels = [];
    for (let c = 0; c < buffer.numberOfChannels; c++) {
      channels.push(buffer.getChannelData(c));
    }
    const track = analyze(channels, buffer.sampleRate);
    const source = context.createBufferSource();
    source.buffer = buffer;
    source.connect(this._gain);
    const start = Math.max(context.currentTime + 0.03, this._until);
    source.start(start);
    this._until = start + buffer.duration;
    this._parts.push({start, end: this._until, track, source});
  }

  done() {
    this._done = true;
    this._loop();
  }

  stop() {
    this._silence();
    this._ended();
  }

  setMuted(muted) {
    this._muted = muted;
    if (this._gain) {
      this._gain.gain.value = muted ? 0 : 1;
    }
  }

  _silence() {
    for (const part of this._parts) {
      part.source.stop();
    }
    this._reset();
    this._mouth(null);
  }

  _mouth(weights) {
    const viewer = this.parentElement && this.parentElement.querySelector('joi-model-viewer');
    if (viewer && viewer.setMouth) {
      viewer.setMouth(weights);
    }
  }

  _ended() {
    this.dispatchEvent(new CustomEvent('voice-ended', {detail: this._last}));
  }

  _loop() {
    if (!this._looping) {
      this._looping = true;
      requestAnimationFrame(() => this._tick());
    }
  }

  _tick() {
    this._looping = false;
    const context = this._context;
    if (context) {
      // what is heard now left the clock a moment ago
      const now = context.currentTime - (context.outputLatency || context.baseLatency || 0);
      this._parts = this._parts.filter(part => part.end > now);
      const part = this._parts[0];
      if (part && part.start <= now) {
        if (!this._heard) {
          this._heard = true;
          this.dispatchEvent(new CustomEvent('voice-started'));
        }
        this._mouth(at(part.track, now - part.start));
      } else {
        this._mouth(null);
      }
    }
    if (this._parts.length || this._loading) {
      this._loop();
    } else if (this._done) {
      this._reset();
      this._ended();
    }
  }
}

if (!customElements.get('spicy-voice')) {
  customElements.define('spicy-voice', SpicyVoice);
}
