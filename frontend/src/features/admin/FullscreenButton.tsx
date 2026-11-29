import { useEffect, useState } from 'react';
import { Maximize2, Minimize2 } from 'lucide-react';
import './fullscreenButton.css';

export function FullscreenButton() {
  const [active, setActive] = useState(() => Boolean(document.fullscreenElement));
  const [error, setError] = useState('');
  useEffect(() => {
    const update = () => setActive(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', update);
    return () => document.removeEventListener('fullscreenchange', update);
  }, []);
  const supported = Boolean(document.fullscreenEnabled && document.documentElement.requestFullscreen);
  async function toggle() {
    setError('');
    try {
      if (document.fullscreenElement) await document.exitFullscreen();
      else await document.documentElement.requestFullscreen();
    } catch {
      setError('Fullscreen could not be opened.');
    }
  }
  return <div className="admin-fullscreen-control"><button className="admin-fullscreen-button" type="button" onClick={() => void toggle()} disabled={!supported} aria-label={!supported ? 'Fullscreen is not supported in this browser' : active ? 'Exit fullscreen' : 'Enter fullscreen'} aria-pressed={active} title={!supported ? 'Fullscreen is not supported in this browser' : active ? 'Exit fullscreen' : 'Enter fullscreen'}>{active ? <Minimize2 aria-hidden="true"/> : <Maximize2 aria-hidden="true"/>}<span>{active ? 'Exit fullscreen' : 'Fullscreen'}</span></button>{error && <span className="admin-fullscreen-error" role="alert">{error}</span>}</div>;
}
