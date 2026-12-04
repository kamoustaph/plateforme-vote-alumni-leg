export type ElectionStatus = 'PREPARATION' | 'PROGRAMME' | 'OUVERT' | 'CLOS';
export type ContestType = 'SINGLE_CANDIDATE' | 'MULTI_CANDIDATE';
export type Answer = 'POUR' | 'CONTRE' | 'NEUTRE';
export type Outcome = 'ELU' | 'NON_ELU' | 'EGALITE' | 'AUCUN_VOTE';

export interface ElectionInfo {
  title: string;
  status: ElectionStatus;
  openingAt: string | null;
  closingAt: string | null;
  serverTime: string;
  timezone: string;
  loginMethods: string[];
  /** Les inscriptions en ligne sont ouvertes. */
  registrationOpen: boolean;
}

export interface RegistrationInput { firstName: string; lastName: string; whatsapp: string; email: string; }
export interface RegistrationResult { message: string; channel: string; email: string; }

export interface BallotCandidate {
  id: number;
  firstName: string;
  lastName: string;
  photoUrl: string | null;
}

export interface BallotContest {
  id: number;
  title: string;
  sector: string | null;
  type: ContestType;
  candidates: BallotCandidate[];
}

/** Choix pour un poste : id du/de la candidat(e) ou réponse Pour/Contre/Neutre. */
export interface Choice {
  contestId: number;
  candidateId?: number;
  answer?: Answer;
}

export interface OtpRequestResult { message: string; channel: string; }
export interface OtpVerifyResult {
  token: string | null;
  alreadyVoted: boolean;
  firstName: string;
  registrationConfirmed: boolean;
  electionOpen: boolean;
}

export interface ApiError { code: string; message: string; }

// ---------------------------------------------------------------- Admin

export interface LoginResult { token: string; username: string; fullName: string; }

/** registered : inscrits confirmés ; pending : inscriptions non confirmées par le code. */
export interface Participation { registered: number; voted: number; rate: number; pending: number; }

export interface Dashboard {
  title: string;
  status: ElectionStatus;
  openingAt: string | null;
  closingAt: string | null;
  closedManuallyAt: string | null;
  closedBy: string | null;
  serverTime: string;
  participation: Participation;
  problems: string[];
  warnings: string[];
  registrationOpen: boolean;
}

export interface CandidateView {
  id: number;
  contestId: number;
  firstName: string;
  lastName: string;
  photoUrl: string | null;
}

export interface ContestView {
  id: number;
  title: string;
  sector: string | null;
  displayOrder: number;
  type: ContestType | null;
  candidates: CandidateView[];
}

export interface VoterView {
  id: number;
  firstName: string;
  lastName: string;
  whatsapp: string | null;
  email: string | null;
  hasVoted: boolean;
  confirmed: boolean;
  registeredAt: string;
}

export type VoterStatusFilter = 'TOUS' | 'CONFIRMES' | 'EN_ATTENTE' | 'VOTANTS' | 'NON_VOTANTS';
export type VoterSort = 'RECENTS' | 'NOM';

export interface Page<T> { items: T[]; total: number; page: number; size: number; }

export interface CandidateResult {
  candidateId: number;
  firstName: string;
  lastName: string;
  votes: number;
  percent: number;
  winner: boolean;
}

export interface AnswerResult { answer: Answer; votes: number; percent: number; }

export interface ContestResult {
  contestId: number;
  title: string;
  sector: string | null;
  displayOrder: number;
  type: ContestType;
  voters: number;
  candidates: CandidateResult[];
  answers: AnswerResult[];
  outcome: Outcome;
  elected: CandidateResult | null;
  tied: CandidateResult[];
  decision: string;
}

export interface ElectedRow {
  contest: string;
  sector: string | null;
  firstName: string;
  lastName: string;
  votes: number;
  percent: number;
}

export interface Results {
  title: string;
  openingAt: string;
  closedAt: string;
  generatedAt: string;
  participation: Participation;
  totalBallots: number;
  consistent: boolean;
  contests: ContestResult[];
  elected: ElectedRow[];
  ties: ContestResult[];
  notElected: ContestResult[];
}

export interface AuditEntry {
  id: number;
  at: string;
  actor: string;
  action: string;
  details: string | null;
  ipAddress: string | null;
}

export interface AdminAccount {
  id: number;
  username: string;
  fullName: string;
  active: boolean;
  locked: boolean;
}
