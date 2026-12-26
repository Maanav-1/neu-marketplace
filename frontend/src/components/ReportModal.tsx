import { useState, type FormEvent } from 'react';
import { Flag, Loader2 } from 'lucide-react';
import api from '@/api/client';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import FormAlert from '@/components/FormAlert';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog';
import { Textarea } from '@/components/ui/textarea';

/** Matches ReportReason.java in the backend. */
const REPORT_REASONS = [
  { value: 'SPAM', label: 'Spam or misleading' },
  { value: 'INAPPROPRIATE', label: 'Inappropriate content' },
  { value: 'PROHIBITED_ITEM', label: 'Prohibited item' },
  { value: 'SCAM', label: 'Suspected scam' },
  { value: 'HARASSMENT', label: 'Harassment or abuse' },
  { value: 'FAKE_LISTING', label: 'Fake or fraudulent listing' },
  { value: 'WRONG_CATEGORY', label: 'Wrong category' },
  { value: 'OTHER', label: 'Other' },
] as const;

/** A "Report" button that opens a form for reporting a listing to the admins. */
export default function ReportModal({ listingId }: { listingId: number }) {
  const [open, setOpen] = useState(false);

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger className="flex items-center gap-1.5 hover:text-black transition-colors">
        <Flag size={12} /> Report
      </DialogTrigger>
      <DialogContent className="bg-white border-gray-200">
        <DialogHeader>
          <DialogTitle>Report this listing</DialogTitle>
          <DialogDescription>An admin will review it. The seller won't see who reported it.</DialogDescription>
        </DialogHeader>
        <ReportForm listingId={listingId} onDone={() => setOpen(false)} />
      </DialogContent>
    </Dialog>
  );
}

function ReportForm({ listingId, onDone }: { listingId: number; onDone: () => void }) {
  const { toast } = useToast();
  const [reason, setReason] = useState<string>(REPORT_REASONS[0].value);
  const [description, setDescription] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      await api.post('/reports', { reportType: 'LISTING', targetId: listingId, reason, description: description.trim() });
      toast({ title: 'Report sent', description: 'Thanks. An admin will review this listing.' });
      onDone();
    } catch (err) {
      setError(getErrorMessage(err, "We couldn't send your report. Please try again."));
      setSubmitting(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <FormAlert>{error}</FormAlert>
      <div className="space-y-1.5">
        <label htmlFor="report-reason" className="text-sm font-medium text-gray-700">Reason</label>
        <select
          id="report-reason"
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          className="w-full h-10 bg-white border border-gray-200 rounded-lg text-sm px-3 focus:border-gray-400 focus:outline-none focus-visible:ring-1 focus-visible:ring-ring"
        >
          {REPORT_REASONS.map(({ value, label }) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </div>
      <div className="space-y-1.5">
        <label htmlFor="report-details" className="text-sm font-medium text-gray-700">
          Details <span className="text-gray-500 font-normal">(optional)</span>
        </label>
        <Textarea
          id="report-details"
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          maxLength={1000}
          placeholder="What should the admins know?"
        />
      </div>
      <DialogFooter className="gap-2">
        <Button type="button" variant="outline" onClick={onDone} className="border-gray-200">Cancel</Button>
        <Button type="submit" disabled={submitting} className="bg-black hover:bg-gray-800 text-white">
          {submitting ? <Loader2 className="animate-spin" /> : 'Send report'}
        </Button>
      </DialogFooter>
    </form>
  );
}
