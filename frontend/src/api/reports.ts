import api from '@/api/client';
import type { Listing, PagedResponse } from '@/types';
import type { AdminUser } from '@/types/admin';
import type { Report, ReportStatus, ReportType } from '@/types/report';

export type ReportedListing = Pick<Listing, 'id' | 'slug' | 'title' | 'status'>;

/** One page of reports, with the listings and users they are about. */
export async function fetchReports(status: ReportStatus | undefined, page: number) {
  const { data } = await api.get<PagedResponse<Report>>('/admin/reports', { params: { status, page } });
  const reportedIds = (type: ReportType) =>
    new Set(data.content.filter(({ reportType }) => reportType === type).map(({ targetId }) => targetId));

  const [listings, users] = await Promise.all([
    findListings(reportedIds('LISTING')),
    Promise.all([...reportedIds('USER')].map(async (id) => (await api.get<AdminUser>(`/admin/users/${id}`)).data)),
  ]);
  return {
    reports: data.content,
    totalPages: data.totalPages,
    listings,
    users: new Map(users.map((user) => [user.id, user])),
  };
}

/**
 * Reports only carry a listing's id, and the API has no way to ask for one listing by id. This goes
 * through the admin list, which also includes deleted listings, until every id has been found.
 */
async function findListings(ids: Set<number>) {
  const found = new Map<number, ReportedListing>();
  let isLastPage = false;
  for (let page = 0; found.size < ids.size && !isLastPage; page++) {
    const { data } = await api.get<PagedResponse<ReportedListing>>('/admin/listings', { params: { page, size: 100 } });
    for (const listing of data.content) {
      if (ids.has(listing.id)) found.set(listing.id, listing);
    }
    isLastPage = data.last;
  }
  return found;
}

export async function reviewReport(reportId: number, status: ReportStatus) {
  await api.patch(`/admin/reports/${reportId}/review`, { status });
}

export async function blockUser(userId: number, reason: string) {
  await api.post(`/admin/users/${userId}/block`, { reason });
}
