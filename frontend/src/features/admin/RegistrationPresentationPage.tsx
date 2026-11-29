import {Link} from 'react-router-dom';
import {ArrowLeft, Smartphone} from 'lucide-react';
import {QRCodeSVG} from 'qrcode.react';
import {FullscreenButton} from './FullscreenButton';
import logos from '../../assets/participant/official-header.webp';
import artwork from '../../assets/participant/poster-art.webp';
import './registrationPresentation.css';

export function RegistrationPresentationPage(){
 const registrationUrl=new URL('/',window.location.origin).href;
 const hostname=window.location.hostname.toLowerCase();
 const localOnly=hostname==='localhost'||hostname.endsWith('.localhost')||hostname==='[::1]'||hostname==='::1'||hostname==='0.0.0.0'||/^127\./.test(hostname);
 return <div className="registration-presentation"><header className="registration-presentation-header"><Link className="presentation-back" to="/admin"><ArrowLeft aria-hidden="true"/> <span>Dashboard</span></Link><img src={logos} alt="N7 Geeks, Google Developer Groups On Campus, UH2C ENSET, AWS Cloud Clubs and FDE"/><FullscreenButton/></header><main className="presentation-main"><div className="presentation-intro"><p className="presentation-eyebrow">Welcome to the event</p><h1>THE BIG BANG</h1><p className="presentation-tagline">Three worlds. One beginning.</p></div><div className="presentation-content"><img className="presentation-art" src={artwork} alt="Three people reaching toward a central point against blue, purple and yellow shapes"/><section className="presentation-registration" aria-labelledby="presentation-register-title"><div className="presentation-register-heading"><Smartphone aria-hidden="true"/><div><p>Join the experience</p><h2 id="presentation-register-title">Scan to register</h2></div></div><div className="presentation-qr"><QRCodeSVG value={registrationUrl} level="M" marginSize={4} size={360} title={`Registration QR code for ${registrationUrl}`}/></div><p className="presentation-instruction">Scan with your phone to get your participant number.</p><a className="presentation-url" href={registrationUrl}>{registrationUrl}</a>{localOnly&&<p className="presentation-warning" role="status">This address is local to this computer. Open this page using an address that participants’ phones can reach before displaying the QR code.</p>}</section></div></main></div>;
}
