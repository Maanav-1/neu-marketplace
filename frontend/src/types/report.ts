export type ReportType = 'LISTING' | 'USER' | 'MESSAGE';
export type ReportStatus = 'PENDING' | 'REVIEWED' | 'ACTION_TAKEN' | 'DISMISSED';

/** Matches ReportResponse.java. */
export interface Report {
  id: number;
  reporter: { id: number; name: string; email: string };
  reportType: ReportType;
  /** The id of the listing, user or message, depending on `reportType`. */
  targetId: number;
  reason: string;
  reasonDisplayName: string;
  description: string | null;
  status: ReportStatus;
  reviewedBy: { id: number; name: string } | null;
  adminNotes: string | null;
  reviewedAt: string | null;
  createdAt: string;
}
