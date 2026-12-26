import { useCallback, useState, type ComponentProps } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle, ExternalLink, ShieldBan, Trash2, X } from 'lucide-react';
import api from '@/api/client';
import { fetchListing } from '@/api/listings';
import { blockUser, fetchReports, reviewReport, type ReportedListing } from '@/api/reports';
import { useLoad } from '@/hooks/useLoad';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import ConfirmDialog from '@/components/ConfirmDialog';
import LoadError from '@/components/LoadError';
import Spinner from '@/components/Spinner';
import { Button } from '@/components/ui/button';
import type { AdminUser } from '@/types/admin';
import type { Report, ReportStatus } from '@/types/report';

const STATUS_LABELS: Record<ReportStatus, string> = {
  PENDING: 'Pending',
  REVIEWED: 'Reviewed',
  ACTION_TAKEN: 'Action taken',
  DISMISSED: 'Dismissed',
};

export default function ReportManagement() {
  const { toast } = useToast();
  const [pendingOnly, setPendingOnly] = useState(true);
  const [page, setPage] = useState(0);
  const [busyId, setBusyId] = useState<number | null>(null);

  const loadReports = useCallback(() => fetchReports(pendingOnly ? 'PENDING' : undefined, page), [pendingOnly, page]);
  const { data, error, loading, reload } = useLoad(loadReports, "We couldn't load the reports. Please try again.");

  const showReports = (onlyPending: boolean) => {
    setPendingOnly(onlyPending);
    setPage(0);
  };

  /** Closes a report. When there is an `action`, the report is only closed once that has worked. */
  const closeReport = async (report: Report, status: ReportStatus, action?: () => Promise<unknown>) => {
    setBusyId(report.id);
    let actionDone = false;
    try {
      if (action) {
        await action();
        actionDone = true;
      }
      await reviewReport(report.id, status);
      toast({ title: `Report #${report.id}: ${STATUS_LABELS[status].toLowerCase()}` });

      const leavesEmptyPage = pendingOnly && page > 0 && data?.reports.length === 1;
      if (leavesEmptyPage) setPage(page - 1);
      else reload();
    } catch (err) {
      toast({
        variant: 'destructive',
        title: actionDone ? 'That worked, but the report is still open' : "Couldn't update the report",
        description: getErrorMessage(err),
      });
      if (actionDone) reload();
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="max-w-4xl mx-auto py-8 space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold text-black">Reports</h1>
        <div className="flex gap-1.5">
          <FilterButton active={pendingOnly} onClick={() => showReports(true)}>Pending</FilterButton>
          <FilterButton active={!pendingOnly} onClick={() => showReports(false)}>All</FilterButton>
        </div>
      </div>

      {loading ? (
        <Spinner />
      ) : !data ? (
        <LoadError message={error} onRetry={reload} />
      ) : data.reports.length === 0 ? (
        <div className="text-center py-16 border border-dashed border-gray-200 rounded-lg">
          <CheckCircle className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-600 font-medium">{pendingOnly ? 'No pending reports' : 'No reports yet'}</p>
        </div>
      ) : (
        <>
          <ul aria-label="Reports" className="space-y-3">
            {data.reports.map((report) => (
              <ReportCard
                key={report.id}
                report={report}
                listing={report.reportType === 'LISTING' ? data.listings.get(report.targetId) : undefined}
                user={report.reportType === 'USER' ? data.users.get(report.targetId) : undefined}
                busy={busyId !== null}
                onClose={(status, action) => closeReport(report, status, action)}
              />
            ))}
          </ul>

          {data.totalPages > 1 && (
            <div className="flex items-center justify-center gap-3 text-sm text-gray-500">
              <Button variant="outline" size="sm" className="border-gray-200" disabled={page === 0} onClick={() => setPage(page - 1)}>
                Previous
              </Button>
              Page {page + 1} of {data.totalPages}
              <Button variant="outline" size="sm" className="border-gray-200" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>
                Next
              </Button>
            </div>
          )}
        </>
      )}
    </div>
  );
}

function FilterButton({ active, ...props }: { active: boolean; onClick: () => void; children: string }) {
  return (
    <button
      aria-pressed={active}
      className={`px-2.5 py-1 rounded text-xs font-medium transition-all border ${active
        ? 'bg-black border-black text-white'
        : 'bg-white border-gray-200 text-gray-600 hover:border-gray-400 hover:text-black'
        }`}
      {...props}
    />
  );
}

interface ReportCardProps {
  report: Report;
  /** The reported listing or user. Missing if it no longer exists, and for reported messages. */
  listing?: ReportedListing;
  user?: AdminUser;
  busy: boolean;
  onClose: (status: ReportStatus, action?: () => Promise<unknown>) => void;
}

function ReportCard({ report, listing, user, busy, onClose }: ReportCardProps) {
  const isPending = report.status === 'PENDING';
  const liveListing = listing && listing.status !== 'DELETED' ? listing : undefined;
  const canBlockUser = user && !user.blocked && user.role !== 'ADMIN';
  const blockReason = `Reported: ${report.reasonDisplayName}`;

  const blockSeller = async (slug: string) => {
    const { seller } = await fetchListing(slug);
    await blockUser(seller.id, blockReason);
  };

  return (
    <li className="p-4 border border-gray-200 rounded-lg bg-white space-y-3">
      <div className="flex flex-wrap gap-2 items-center text-xs text-gray-500">
        <span className="bg-gray-100 text-gray-700 font-medium px-2 py-0.5 rounded">{report.reasonDisplayName}</span>
        <span className={`px-2 py-0.5 rounded border ${isPending ? 'border-black text-black' : 'border-gray-200'}`}>
          {STATUS_LABELS[report.status]}
        </span>
        <span>#{report.id}</span>
        <span>{new Date(report.createdAt).toLocaleDateString()}</span>
      </div>

      <p className="text-sm font-medium text-black">{describeTarget(report, listing, user)}</p>
      {report.description && <p className="text-sm text-gray-700 whitespace-pre-wrap break-words">{report.description}</p>}

      <div className="text-xs text-gray-500 space-y-0.5">
        <p>Reported by {report.reporter.name} ({report.reporter.email})</p>
        {report.reviewedBy && report.reviewedAt && (
          <p>Reviewed by {report.reviewedBy.name} on {new Date(report.reviewedAt).toLocaleDateString()}</p>
        )}
        {report.adminNotes && <p>Notes: {report.adminNotes}</p>}
      </div>

      <div className="flex flex-wrap gap-1.5">
        {liveListing && (
          <Button asChild size="sm" variant="outline" className="border-gray-200 hover:bg-gray-50">
            <Link to={`/listings/${liveListing.slug}`}><ExternalLink /> View listing</Link>
          </Button>
        )}
        {isPending && (
          <>
            {liveListing && (
              <>
                <ConfirmDialog
                  trigger={<DangerButton disabled={busy}><Trash2 /> Delete listing</DangerButton>}
                  title={`Delete "${liveListing.title}"?`}
                  description="The listing will be removed from the marketplace and this report closed."
                  confirmLabel="Delete listing"
                  onConfirm={() => onClose('ACTION_TAKEN', () => api.delete(`/admin/listings/${liveListing.id}`))}
                  destructive
                />
                <ConfirmDialog
                  trigger={<DangerButton disabled={busy}><ShieldBan /> Block seller</DangerButton>}
                  title={`Block the seller of "${liveListing.title}"?`}
                  description="They won't be able to sign in until an admin unblocks them. The listing stays up."
                  confirmLabel="Block seller"
                  onConfirm={() => onClose('ACTION_TAKEN', () => blockSeller(liveListing.slug))}
                  destructive
                />
              </>
            )}
            {canBlockUser && (
              <ConfirmDialog
                trigger={<DangerButton disabled={busy}><ShieldBan /> Block user</DangerButton>}
                title={`Block ${user.name}?`}
                description="They won't be able to sign in until an admin unblocks them."
                confirmLabel="Block user"
                onConfirm={() => onClose('ACTION_TAKEN', () => blockUser(user.id, blockReason))}
                destructive
              />
            )}
            <Button size="sm" variant="outline" className="border-gray-200 hover:bg-gray-50" disabled={busy} onClick={() => onClose('DISMISSED')}>
              <X /> Dismiss
            </Button>
            <Button size="sm" className="bg-black hover:bg-gray-800 text-white" disabled={busy} onClick={() => onClose('REVIEWED')}>
              <CheckCircle /> Mark reviewed
            </Button>
          </>
        )}
      </div>
    </li>
  );
}

function DangerButton(props: ComponentProps<typeof Button>) {
  return <Button size="sm" variant="outline" className="border-gray-200 text-red-600 hover:text-red-600 hover:bg-red-50" {...props} />;
}

function describeTarget({ reportType, targetId }: Report, listing?: ReportedListing, user?: AdminUser) {
  if (reportType === 'MESSAGE') return `Message #${targetId}`;
  if (reportType === 'USER') return user ? `User: ${user.name} (${user.email})${user.blocked ? ', blocked' : ''}` : `User #${targetId}`;
  if (!listing) return `Listing #${targetId} (no longer exists)`;
  return `Listing: ${listing.title}${listing.status === 'ACTIVE' ? '' : ` (${listing.status.toLowerCase()})`}`;
}
