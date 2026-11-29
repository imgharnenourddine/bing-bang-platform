import {test} from 'node:test';
import assert from 'node:assert/strict';
import {build} from 'esbuild';
import {fileURLToPath,URL} from 'node:url';
import {Buffer} from 'node:buffer';
const result=await build({entryPoints:[fileURLToPath(new URL('../src/features/quiz/leaderboardCsv.ts',import.meta.url))],bundle:true,write:false,platform:'node',format:'esm'});
const {leaderboardCsv}=await import(`data:text/javascript;base64,${Buffer.from(result.outputFiles[0].text).toString('base64')}`);
test('exports all server-ranked entries with escaping and formula protection',()=>{
 const csv=leaderboardCsv({totalQuestions:3,maximumScore:300,leaderboard:[{rank:1,participantNumber:2,firstName:'=SUM(1,2)',lastName:'O"Neil',totalScore:200,correctAnswers:2,incorrectAnswers:1,unansweredQuestions:0},{rank:1,participantNumber:10,firstName:'أحمد',lastName:'Test',totalScore:200,correctAnswers:2,incorrectAnswers:0,unansweredQuestions:1}]});
 assert.ok(csv.startsWith('\ufeff'));assert.match(csv,/"'=SUM\(1,2\)"/);assert.match(csv,/"O""Neil"/);assert.match(csv,/"P-002"/);assert.match(csv,/"P-010"/);assert.equal(csv.split('\r\n').filter(Boolean).length,3);assert.match(csv,/"66\.7"/);
});
test('zero questions exports zero accuracy',()=>{const csv=leaderboardCsv({totalQuestions:0,maximumScore:0,leaderboard:[{rank:1,participantNumber:1,firstName:'A',lastName:'B',totalScore:0,correctAnswers:0,incorrectAnswers:0,unansweredQuestions:0}]});assert.match(csv,/"0"\r\n$/);});
