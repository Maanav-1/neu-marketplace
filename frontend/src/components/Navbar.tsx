import { Link } from 'react-router-dom';
import { useAuthStore } from '@/store/authStore';
import { Button } from '@/components/ui/button';
import api from '@/api/client';
import { usePolling } from '@/hooks/usePolling';
import { useCallback, useState } from 'react';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {
  LayoutDashboard,
  MessageSquare,
  PlusCircle,
  User,
  LogOut,
  Package,
  Heart,
  Settings,
  ChevronDown
} from 'lucide-react';

const navLinkClass = 'text-gray-600 hover:text-black hover:bg-gray-100 h-8 px-3 text-sm font-medium';

export default function Navbar() {
  const { user, logout } = useAuthStore();
  const [unreadCount, setUnreadCount] = useState(0);
  const userId = user?.id;

  const fetchUnreadCount = useCallback(async () => {
    if (!userId) return;
    try {
      const { data } = await api.get('/conversations/total-unread');
      setUnreadCount(data.totalUnread);
    } catch (error) {
      console.error('Failed to fetch unread count', error);
    }
  }, [userId]);

  usePolling(fetchUnreadCount, 20_000);

  return (
    <nav className="border-b border-gray-200 bg-white sticky top-0 z-50">
      <div className="flex h-14 items-center justify-between px-4 lg:px-8 max-w-7xl mx-auto">
        {/* Logo */}
        <Link
          to="/"
          className="text-base font-semibold tracking-tight text-black hover:opacity-70 transition-opacity"
        >
          neu<span className="text-gray-500">marketplace</span>
        </Link>

        {/* Navigation */}
        <div className="flex items-center gap-1">
          {user ? (
            <>
              {/* Admin Link */}
              {user.role === 'ADMIN' && (
                <Button asChild variant="ghost" size="sm" className={`${navLinkClass} hidden sm:inline-flex`}>
                  <Link to="/admin">
                    <LayoutDashboard className="mr-1.5 h-4 w-4" /> Admin
                  </Link>
                </Button>
              )}

              {/* My Listings - Desktop */}
              <Button asChild variant="ghost" size="sm" className={`${navLinkClass} hidden md:inline-flex`}>
                <Link to="/my-listings">
                  <Package className="mr-1.5 h-4 w-4" /> My Listings
                </Link>
              </Button>

              {/* Saved - Desktop */}
              <Button asChild variant="ghost" size="sm" className={`${navLinkClass} hidden md:inline-flex`}>
                <Link to="/saved">
                  <Heart className="mr-1.5 h-4 w-4" /> Saved
                </Link>
              </Button>

              {/* Chats */}
              <Button asChild variant="ghost" size="sm" className={`${navLinkClass} relative`}>
                <Link to="/inbox" aria-label={unreadCount > 0 ? `Messages, ${unreadCount} unread` : 'Messages'}>
                  <MessageSquare className="mr-1.5 h-4 w-4" />
                  <span className="hidden sm:inline">Messages</span>
                  {unreadCount > 0 && (
                    <span className="absolute top-1.5 right-1.5 sm:top-0.5 sm:right-0.5 h-2 w-2 rounded-full bg-red-500 animate-pulse ring-2 ring-white" />
                  )}
                </Link>
              </Button>

              {/* User Dropdown Menu */}
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button
                    variant="ghost"
                    size="sm"
                    aria-label="Account menu"
                    className="text-gray-600 hover:text-black hover:bg-gray-100 h-8 px-2"
                  >
                    <div className="h-6 w-6 rounded-full bg-gray-200 flex items-center justify-center">
                      <User className="h-3.5 w-3.5 text-gray-600" />
                    </div>
                    <ChevronDown className="h-3 w-3 ml-1 hidden sm:block" />
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" className="w-48 bg-white border-gray-200 shadow-lg">
                  <div className="px-3 py-2 border-b border-gray-100">
                    <p className="text-sm font-medium text-black truncate">{user.name}</p>
                    <p className="text-xs text-gray-500 truncate">{user.email}</p>
                  </div>

                  {/* Mobile only links */}
                  <DropdownMenuItem asChild className="cursor-pointer text-gray-700 focus:bg-gray-100 md:hidden">
                    <Link to="/my-listings">
                      <Package className="mr-2 h-4 w-4" /> My Listings
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuItem asChild className="cursor-pointer text-gray-700 focus:bg-gray-100 md:hidden">
                    <Link to="/saved">
                      <Heart className="mr-2 h-4 w-4" /> Saved Items
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuSeparator className="md:hidden bg-gray-100" />

                  <DropdownMenuItem asChild className="cursor-pointer text-gray-700 focus:bg-gray-100">
                    <Link to="/profile">
                      <Settings className="mr-2 h-4 w-4" /> Settings
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuSeparator className="bg-gray-100" />
                  <DropdownMenuItem
                    className="cursor-pointer text-red-600 focus:text-red-600 focus:bg-red-50"
                    onClick={logout}
                  >
                    <LogOut className="mr-2 h-4 w-4" /> Sign Out
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>

              {/* List Item Button */}
              <Button asChild size="sm" className="bg-black hover:bg-gray-800 text-white font-medium h-8 w-8 sm:w-auto px-0 sm:px-3 text-sm ml-2">
                <Link to="/create" aria-label="Sell an item">
                  <PlusCircle className="h-4 w-4" />
                  <span className="hidden sm:inline">Sell</span>
                </Link>
              </Button>
            </>
          ) : (
            <div className="flex items-center gap-2">
              <Button asChild variant="ghost" size="sm" className={navLinkClass}>
                <Link to="/login">Log in</Link>
              </Button>
              <Button asChild size="sm" className="bg-black hover:bg-gray-800 text-white font-medium h-8 px-4 text-sm">
                <Link to="/signup">Sign Up</Link>
              </Button>
            </div>
          )}
        </div>
      </div>
    </nav>
  );
}
