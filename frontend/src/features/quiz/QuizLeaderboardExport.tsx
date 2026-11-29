import {useEffect,useState} from 'react';
import {Download} from 'lucide-react';
import {ApiError} from '../../services/api';
import {downloadLeaderboardCsv} from './leaderboardCsv';
import {participantQuizApi,type QuizAttempt} from './participantQuizApi';

export function QuizLeaderboardExport({quizId}:{quizId:string}) {
 const [attempts,setAttempts]=useState<QuizAttempt[]>([]);const [selected,setSelected]=useState('');const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [attemptsError,setAttemptsError]=useState(false);
 useEffect(()=>{let active=true;setSelected('');setAttemptsError(false);participantQuizApi.attempts().then(items=>{if(active)setAttempts(items);}).catch(()=>{if(active){setAttempts([]);setAttemptsError(true);}});return()=>{active=false;};},[quizId]);
 async function download(){if(busy)return;setBusy(true);setError('');try{const result=await participantQuizApi.leaderboard(selected||undefined);downloadLeaderboardCsv(result);}catch(e){setError(e instanceof ApiError&&e.status===409?'The current leaderboard is available after the quiz starts.':'Unable to export the leaderboard. Please try again.');}finally{setBusy(false);}}
 return <section className="prize-list quiz-leaderboard-export" aria-labelledby="leaderboard-export-title"><div><h2 id="leaderboard-export-title">Leaderboard export</h2><p>Download the full ranking as a CSV file.</p></div><div className="quiz-leaderboard-export-actions">{attempts.length>0&&<label>Quiz attempt<select value={selected} onChange={event=>setSelected(event.target.value)} disabled={busy}><option value="">Current attempt</option>{attempts.map(item=><option key={item.quizId} value={item.quizId}>{item.title} · {item.status==='INTERRUPTED'?'Interrupted':'Completed'} · {new Date(item.finishedAt).toLocaleString()}</option>)}</select></label>}<button className="prize-primary" type="button" disabled={busy} onClick={()=>void download()}><Download aria-hidden="true"/>{busy?'Exporting…':'Export leaderboard CSV'}</button></div>{attemptsError&&<p role="status">Previous attempts could not be loaded. You can still export the current attempt.</p>}{error&&<p className="prize-error" role="alert">{error}</p>}</section>;
}
