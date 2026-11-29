import type {Leaderboard} from './participantQuizApi';

// Spreadsheet programs can evaluate cells that begin with formula characters.
function csvCell(value:string|number):string {
 let text=String(value);
 if (/^\s*[=+\-@]/u.test(text)||text.startsWith('\t')||text.startsWith('\r')) text=`'${text}`;
 return `"${text.replaceAll('"','""')}"`;
}
export function leaderboardCsv(data:Leaderboard):string {
 const header=['Rank','Participant number','First name','Last name','Score','Maximum score','Correct','Incorrect','No answer','Accuracy (%)'];
 const rows=data.leaderboard.map(entry=>[entry.rank,`P-${String(entry.participantNumber).padStart(3,'0')}`,entry.firstName,entry.lastName,entry.totalScore,data.maximumScore,entry.correctAnswers,entry.incorrectAnswers,entry.unansweredQuestions,data.totalQuestions?Math.round(entry.correctAnswers/data.totalQuestions*1000)/10:0]);
 return '\ufeff'+[header,...rows].map(row=>row.map(csvCell).join(',')).join('\r\n')+'\r\n';
}
export function downloadLeaderboardCsv(data:Leaderboard):void {
 const url=URL.createObjectURL(new Blob([leaderboardCsv(data)],{type:'text/csv;charset=utf-8'}));
 const anchor=document.createElement('a');anchor.href=url;anchor.download='quiz-leaderboard.csv';anchor.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}
