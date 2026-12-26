import { Link } from 'react-router-dom';
import api from '@/api/client';
import { useLoad } from '@/hooks/useLoad';
import LoadError from '@/components/LoadError';
import Spinner from '@/components/Spinner';
import type { DashboardStats } from '@/types/admin';
import {
  Users,
  Package,
  AlertTriangle,
  MessageSquare,
  ArrowRight
} from 'lucide-react';
import { Button } from '@/components/ui/button';

const loadStats = async () => (await api.get<DashboardStats>('/admin/dashboard')).data;

export default function AdminDashboard() {
  const { data: stats, error, loading, reload } = useLoad(loadStats, "We couldn't load the dashboard. Please try again.");

  if (loading) return <Spinner />;
  if (!stats) return (
    <div className="max-w-5xl mx-auto py-8">
      <LoadError message={error} onRetry={reload} />
    </div>
  );

  const statCards = [
    { title: "Users", value: stats.totalUsers, sub: `+${stats.newUsersToday} today`, icon: Users },
    { title: "Listings", value: stats.activeListings, sub: `Avg $${stats.averageListingPrice.toFixed(0)}`, icon: Package },
    { title: "Reports", value: stats.pendingReports, sub: `${stats.totalReports} total`, icon: AlertTriangle, link: "/admin/reports" },
    { title: "Chats", value: stats.totalConversations, sub: `${stats.totalMessages} messages`, icon: MessageSquare },
  ];

  return (
    <div className="max-w-5xl mx-auto py-8 space-y-8">
      {/* Header */}
      <div>
        <h1 className="text-2xl font-semibold text-black">Dashboard</h1>
        <p className="text-gray-500 text-sm mt-0.5">Marketplace overview</p>
      </div>

      {/* Stats Grid */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        {statCards.map((card, i) => (
          <div key={i} className="relative p-4 border border-gray-200 rounded-lg bg-white hover:border-gray-300 transition-colors">
            <div className="flex items-center justify-between mb-2">
              <span className="text-xs font-medium text-gray-500">{card.title}</span>
              <card.icon className="h-4 w-4 text-gray-400" />
            </div>
            <div className="text-2xl font-semibold text-black">{card.value}</div>
            <p className="text-xs text-gray-400 mt-1">{card.sub}</p>
            {card.link && (
              <Link to={card.link} className="absolute inset-0">
                <span className="sr-only">View {card.title}</span>
              </Link>
            )}
          </div>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Category breakdown */}
        <div className="p-4 border border-gray-200 rounded-lg bg-white">
          <h2 className="text-sm font-medium text-black mb-4">By Category</h2>
          <div className="space-y-3">
            {Object.entries(stats.listingsByCategory).map(([cat, count]) => (
              <div key={cat} className="flex items-center justify-between text-sm">
                <span className="text-gray-600 capitalize">{cat.toLowerCase().replace('_', ' ')}</span>
                <div className="flex items-center gap-3 flex-1 px-4">
                  <div className="h-1.5 flex-1 bg-gray-100 rounded-full overflow-hidden">
                    <div className="h-full bg-black rounded-full" style={{ width: `${(count / stats.totalListings) * 100}%` }} />
                  </div>
                  <span className="font-medium text-gray-700 w-6 text-right">{count}</span>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Quick Actions */}
        <div className="p-4 border border-gray-200 rounded-lg bg-white">
          <h2 className="text-sm font-medium text-black mb-4">Quick Access</h2>
          <div className="space-y-2">
            <Button asChild variant="outline" className="w-full justify-between border-gray-200 hover:bg-gray-50 h-10 text-sm">
              <Link to="/admin/users">User Management <ArrowRight size={14} /></Link>
            </Button>
            <Button asChild variant="outline" className="w-full justify-between border-gray-200 hover:bg-gray-50 h-10 text-sm">
              <Link to="/admin/reports">Moderation Queue <ArrowRight size={14} /></Link>
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
