import {api} from '../../services/api';
import type {Status} from './adminQuizApi';
export interface ParticipantQuizState {quizId:string;title:string;status:Status;currentQuestionId:string|null;currentQuestionPosition:number|null;totalQuestions:number;questionText:string|null;options:{id:string;text:string;position:number}[];questionDeadline:string|null;serverTime:string;hasAnswered:boolean;selectedOptionId:string|null;canSubmitAnswer:boolean;lifecycleVersion:number;pausedAt:string|null}
export interface Feedback {hasAnswered:boolean;correct:boolean|null;awardedPoints:number;questionPoints:number}
export interface PersonalResult {title:string;totalQuestions:number;correctAnswers:number;incorrectAnswers:number;unansweredQuestions:number;totalScore:number;maximumScore:number;accuracyPercentage:number}
export interface QuizAttempt {quizId:string;title:string;finishedAt:string;status:'FINISHED'|'INTERRUPTED'}
export interface LeaderboardEntry {rank:number;participantNumber:number;firstName:string;lastName:string;totalScore:number;correctAnswers:number;incorrectAnswers:number;unansweredQuestions:number}
export interface Leaderboard {status:Status|'INTERRUPTED';title:string;totalQuestions:number;maximumScore:number;totalParticipants:number;finishedAt:string|null;leaderboard:LeaderboardEntry[]}
export const participantQuizApi={
 status:async()=> (await api.get<ParticipantQuizState>('/quiz/status')).data,
 submit:async(questionId:string,optionId:string)=>{await api.post('/quiz/answers',{questionId,optionId});},
 feedback:async(id:string)=> (await api.get<Feedback>(`/quiz/questions/${id}/feedback`)).data,
 result:async()=> (await api.get<PersonalResult>('/quiz/me/results')).data,
 leaderboard:async(id?:string)=> (await api.get<Leaderboard>(id?`/admin/quiz/attempts/${id}/leaderboard`:'/admin/quiz/leaderboard')).data,
 attempts:async()=> (await api.get<QuizAttempt[]>('/admin/quiz/attempts')).data,
};
