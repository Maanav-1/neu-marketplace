import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { Send, ArrowLeft, Loader2 } from 'lucide-react';
import api from '@/api/client';
import { useLoad } from '@/hooks/useLoad';
import { usePolling } from '@/hooks/usePolling';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import { mergeMessages } from '@/lib/messages';
import LoadError from '@/components/LoadError';
import Spinner from '@/components/Spinner';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import type { ChatMessage, Conversation } from '@/types/chat';

const POLL_INTERVAL = 3000;
const LOAD_ERROR = "We couldn't load this conversation. Please try again.";

export default function Chat() {
  const { conversationId } = useParams<{ conversationId: string }>();
  const { toast } = useToast();

  const loadConversation = useCallback(
    async () => (await api.get<Conversation>(`/conversations/${conversationId}`)).data,
    [conversationId],
  );
  const { data: conversation, error: conversationError, reload } = useLoad(loadConversation, LOAD_ERROR);

  /** Null until the first load succeeds. */
  const [messages, setMessages] = useState<ChatMessage[] | null>(null);
  const [pollError, setPollError] = useState('');
  const [newMessage, setNewMessage] = useState('');
  const [sending, setSending] = useState(false);

  /**
   * The newest message a poll has returned. Our own messages don't count until a poll returns them.
   * Chosen by time, because the database can give a newer message a smaller id.
   */
  const newest = useRef<ChatMessage>(undefined);
  const scrollContainer = useRef<HTMLDivElement>(null);
  const isNearBottom = useRef(true);

  const fetchMessages = useCallback(async () => {
    try {
      // The backend marks the messages it returns as read. Older versions ignore afterId and
      // return the whole conversation, which merging by id handles too.
      const { data } = await api.get<ChatMessage[]>(`/conversations/${conversationId}/messages`, {
        params: { afterId: newest.current?.id },
      });
      newest.current = mergeMessages(newest.current ? [newest.current] : [], data).at(-1);
      setMessages((current) => mergeMessages(current ?? [], data));
      setPollError('');
    } catch (err) {
      setPollError(getErrorMessage(err, LOAD_ERROR));
    }
  }, [conversationId]);

  const pollNow = usePolling(fetchMessages, POLL_INTERVAL);

  // Follow new messages, unless the user has scrolled up to read older ones
  const messageCount = conversation && messages ? messages.length : 0;
  useEffect(() => {
    const container = scrollContainer.current;
    if (container && isNearBottom.current) container.scrollTo({ top: container.scrollHeight, behavior: 'smooth' });
  }, [messageCount]);

  const handleScroll = ({ currentTarget }: React.UIEvent<HTMLDivElement>) => {
    const { scrollHeight, scrollTop, clientHeight } = currentTarget;
    isNearBottom.current = scrollHeight - scrollTop - clientHeight < 100;
  };

  const loadError = conversationError || (messages ? '' : pollError);
  const isReady = conversation && messages;

  const retry = () => {
    setPollError('');
    if (!conversation) reload();
    if (!messages) pollNow();
  };

  const handleSend = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newMessage.trim() || sending) return;

    setSending(true);
    try {
      const { data: sent } = await api.post<ChatMessage>(`/conversations/${conversationId}/messages`, { content: newMessage });
      // Keep anything typed while the message was on its way
      setNewMessage((current) => (current === newMessage ? '' : current));
      isNearBottom.current = true;
      setMessages((current) => current && mergeMessages(current, [sent]));
    } catch (err) {
      toast({
        variant: 'destructive',
        title: "Message not sent",
        description: getErrorMessage(err, 'Your message is still in the box. Please try again.'),
      });
    } finally {
      setSending(false);
    }
  };

  return (
    <div className="h-[calc(100vh-120px)] flex flex-col max-w-2xl mx-auto bg-white border border-gray-200 rounded-lg overflow-hidden">
      {/* Chat Header */}
      <div className="px-4 py-3 border-b border-gray-200 flex items-center gap-3 shrink-0">
        <Button asChild variant="ghost" size="icon" className="text-gray-500 hover:text-black h-8 w-8">
          <Link to="/inbox" aria-label="Back to messages">
            <ArrowLeft size={18} />
          </Link>
        </Button>
        <div className="flex-1 min-w-0">
          <h1 className="font-medium text-black text-sm truncate">
            {conversation?.otherParticipant.name}
          </h1>
          <p className="text-xs text-gray-500 truncate">
            {conversation?.listing.title}
          </p>
        </div>
      </div>

      {/* Messages Area */}
      <div ref={scrollContainer} onScroll={handleScroll} className="flex-1 overflow-y-auto px-4 py-4">
        {loadError ? (
          <LoadError message={loadError} onRetry={retry} />
        ) : !isReady ? (
          <Spinner />
        ) : messages.length === 0 ? (
          <p className="text-center text-gray-500 text-sm py-10">No messages yet. Start the conversation!</p>
        ) : (
          <div className="space-y-2">
            {messages.map((msg) => (
              <div key={msg.id} className={`flex ${msg.isOwnMessage ? 'justify-end' : 'justify-start'}`}>
                <div className={`max-w-[75%] px-3 py-2 rounded-lg text-sm break-words ${msg.isOwnMessage
                  ? 'bg-black text-white'
                  : 'bg-gray-100 text-gray-800'
                  }`}>
                  {msg.content}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* A failed poll keeps the messages on screen and says they may be out of date */}
      {isReady && pollError && (
        <p role="status" className="px-4 py-1.5 text-xs text-gray-500 bg-gray-50 border-t border-gray-200 shrink-0">
          New messages can't be loaded right now. Trying again...
        </p>
      )}

      {/* Message Input */}
      <form onSubmit={handleSend} className="px-4 py-3 border-t border-gray-200 shrink-0 flex gap-2">
        <Input
          value={newMessage}
          onChange={(e) => setNewMessage(e.target.value)}
          placeholder="Type a message..."
          aria-label="Message"
          className="flex-1 h-9 bg-white border-gray-200 focus:border-gray-400 focus:ring-0 text-sm"
        />
        <Button
          type="submit"
          disabled={sending || !newMessage.trim()}
          aria-label="Send message"
          className="bg-black hover:bg-gray-800 h-9 w-9"
          size="icon"
        >
          {sending ? <Loader2 className="animate-spin" size={16} /> : <Send size={16} />}
        </Button>
      </form>
    </div>
  );
}
