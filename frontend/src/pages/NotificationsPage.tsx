import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { clearReadNotifications, deleteNotification, getNotifications, markAllNotificationsRead,
  markNotificationRead, getUnreadNotificationCount, type Notification, type Page } from '../api/client';

export function NotificationsPage() {
  const navigate = useNavigate();
  const [page, setPage] = useState<Page<Notification> | null>(null);
  const [tab, setTab] = useState<'all' | 'unread' | 'inventory' | 'purchase' | 'festival' | 'system'>('all');
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');
  const [unreadCount, setUnreadCount] = useState(0);

  async function load() {
    const controller = new AbortController(); setLoading(true);
    const type = tab === 'inventory' ? 'LOW_STOCK,OUT_OF_STOCK,STOCK_ADJUSTMENT' : tab === 'purchase' ? 'PURCHASE_STATUS,SUPPLIER_ALERT' : tab === 'festival' ? 'FESTIVAL_DEMAND' : tab === 'system' ? 'SYSTEM' : undefined;
    const read = tab === 'unread' ? false : undefined;
    try {
      const [notificationPage, count] = await Promise.all([
        getNotifications({ type, read, search: search || undefined }, controller.signal),
        getUnreadNotificationCount(controller.signal),
      ]);
      setPage(notificationPage); setUnreadCount(count); setError('');
    }
    catch (reason) { if (!controller.signal.aborted) setError(reason instanceof Error ? reason.message : 'Notifications could not be loaded.'); }
    finally { if (!controller.signal.aborted) setLoading(false); }
  }

  useEffect(() => {
    void load();
    const interval = window.setInterval(() => {
      if (!document.hidden) void load();
    }, 30000);
    return () => window.clearInterval(interval);
  }, [tab, search]);

  async function openNotification(notification: Notification) {
    try {
      if (!notification.readAt) await markNotificationRead(notification.id);
      if (notification.relatedEntityType === 'PRODUCT') navigate('/');
      if (notification.relatedEntityType === 'PURCHASE') navigate(`/purchases/${notification.relatedEntityId}`);
      if (notification.relatedEntityType === 'FESTIVAL_EVENT') navigate('/festivals');
      await load();
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Notification could not be opened.'); }
  }

  async function markAll() { try { await markAllNotificationsRead(); setFeedback('All notifications marked as read.'); await load(); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not update notifications.'); } }
  async function clearRead() { try { await clearReadNotifications(); setFeedback('Read notifications cleared.'); await load(); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not clear notifications.'); } }
  async function remove(id: number) { try { await deleteNotification(id); setFeedback('Notification deleted.'); await load(); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Notification could not be deleted.'); } }

  return <div className="workspace">
    <div className="page-heading"><div><p className="eyebrow">Activity Centre</p><h1>Notifications</h1><p className="intro">{unreadCount} unread · Real events from inventory and purchase operations.</p></div>
      <div className="action-buttons"><button className="button button-secondary" type="button" onClick={() => void markAll()}>Mark all read</button><button className="button button-secondary" type="button" onClick={() => void clearRead()}>Clear read</button></div>
    </div>
    {error && <div className="notice notice-error">{error}</div>} {feedback && <div className="notice notice-success">{feedback}</div>}
    <section className="panel">
      <div className="inline-form"><label>Search<input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search notifications" /></label></div>
      <div className="action-buttons">
        {(['all','unread','inventory','purchase','festival','system'] as const).map((value) => <button key={value} type="button" className={tab === value ? 'button button-primary' : 'button button-secondary'} onClick={() => setTab(value)}>{value[0].toUpperCase()+value.slice(1)}</button>)}
      </div>
    </section>
    <section className="panel">
      {loading ? <div className="loading-panel">Loading notifications…</div> : !page || page.content.length === 0 ? <div className="empty-state"><strong>No notifications</strong><p>New business events will appear here.</p></div> :
      <div className="table-scroll"><table><thead><tr><th>Notification</th><th>Severity</th><th>Created</th><th>Status</th><th></th></tr></thead><tbody>{page.content.map((notification) => <tr key={notification.id}><td><button className="text-button" type="button" onClick={() => void openNotification(notification)}><strong>{notification.title}</strong></button><small>{notification.message}</small></td><td>{notification.severity}</td><td>{new Date(notification.createdAt).toLocaleString()}</td><td>{notification.readAt ? 'Read' : 'Unread'}</td><td><button className="text-button" type="button" onClick={() => void remove(notification.id)}>Delete</button></td></tr>)}</tbody></table></div>}
    </section>
  </div>;
}
