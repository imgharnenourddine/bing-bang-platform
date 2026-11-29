import type {Question} from './adminQuizApi';

export interface CsvQuestion {text:string;durationSeconds:number|null;points:number|null;options:{text:string;correct:boolean}[]}
const columns=['question','duration_seconds','points','correct_option',...Array.from({length:10},(_,i)=>`option_${i+1}`)];
const unsafe=(value:string)=>/^\s*[=+\-@]/u.test(value);
function cell(value:string):string {if(unsafe(value))throw new Error('CSV export cannot include text beginning with a spreadsheet formula character (=, +, - or @).');return `"${value.replaceAll('"','""')}"`;}
export function exportQuizCsv(questions:Question[]):string {
 const rows=questions.map(q=>{const options=[...q.options].sort((a,b)=>a.position-b.position);const index=options.findIndex(o=>o.correct);if(index<0||options.filter(o=>o.correct).length!==1)throw new Error('Every question must have exactly one correct option.');return [q.text,String(q.durationSeconds),String(q.points),String(index+1),...Array.from({length:10},(_,i)=>options[i]?.text??'')].map(cell).join(',');});
 return '\ufeff'+[columns.join(','),...rows].join('\r\n')+'\r\n';
}
function rowsFromCsv(input:string):string[][] {
 const rows:string[][]=[];let row:string[]=[];let value='';let quoted=false;let closed=false;
 const field=()=>{row.push(value);value='';closed=false;};const line=()=>{field();rows.push(row);row=[];};
 for(let i=0;i<input.length;i++){const c=input[i];if(quoted){if(c==='"'){if(input[i+1]==='"'){value+='"';i++;}else{quoted=false;closed=true;}}else value+=c;continue;}if(c==='"'){if(value||closed)throw new Error('Invalid quotation in CSV.');quoted=true;}else if(c===','){field();}else if(c==='\n'||c==='\r'){if(c==='\r'&&input[i+1]==='\n')i++;line();}else{if(closed)throw new Error('Unexpected text after a quoted CSV field.');value+=c;}}
 if(quoted)throw new Error('A quoted CSV field was not closed.');if(value||row.length||closed)line();return rows;
}
export function importQuizCsv(input:string):CsvQuestion[] {
 const rows=rowsFromCsv(input.replace(/^\ufeff/,''));const header=rows.shift()?.map(v=>v.trim().toLowerCase());if(!header||header.length<6||header.length>columns.length||header.some((v,i)=>v!==columns[i]))throw new Error('CSV header must be question,duration_seconds,points,correct_option,option_1,option_2 (and optional option_3 through option_10).');
 const filled=rows.filter(row=>row.some(value=>value.trim()));if(!filled.length||filled.length>500)throw new Error('CSV must contain 1 to 500 questions.');
 return filled.map((row,i)=>{const line=i+2;if(row.length!==header.length)throw new Error(`Row ${line}: column count does not match the header.`);const [text,duration,points,correct,...rawOptions]=row;const question=text.trim();if(!question||question.length>2000||unsafe(question))throw new Error(`Row ${line}: question is empty, too long or begins with a spreadsheet formula character.`);const number=(v:string,label:string)=>{if(!v.trim())return null;if(!/^[1-9][0-9]*$/.test(v.trim())||Number(v)>2147483647)throw new Error(`Row ${line}: ${label} must be a positive whole number.`);return Number(v);};const d=number(duration,'duration');const p=number(points,'points');const optionTexts=rawOptions.map(o=>o.trim());const firstBlank=optionTexts.findIndex(o=>!o);if(firstBlank>=0&&optionTexts.slice(firstBlank).some(Boolean))throw new Error(`Row ${line}: options must be consecutive.`);const options=optionTexts.filter(Boolean);if(options.length<2||options.some(o=>o.length>1000||unsafe(o)))throw new Error(`Row ${line}: provide 2–10 valid options without spreadsheet formula characters.`);if(new Set(options.map(o=>o.toLocaleLowerCase())).size!==options.length)throw new Error(`Row ${line}: answer options must be unique.`);const n=number(correct,'correct option');if(n===null||n>options.length)throw new Error(`Row ${line}: correct_option must be the number of an existing option.`);return {text:question,durationSeconds:d,points:p,options:options.map((o,j)=>({text:o,correct:j===n-1}))};});
}

export function downloadQuizCsv(questions:Question[]):void {
 const csv=exportQuizCsv(questions);const url=URL.createObjectURL(new Blob([csv],{type:'text/csv;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download='quiz-questions.csv';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}
