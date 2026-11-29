import { AdminLayout } from './AdminLayout';
import artwork from '../../assets/participant/poster-art.webp';

export function AdminDashboard() {
  return <AdminLayout><main className="admin-welcome"><div className="admin-welcome-heading"><h1>THE BIG BANG</h1><p>Three worlds. One beginning.</p></div><img className="admin-welcome-art" src={artwork} alt="Three people reaching toward a central point, against blue, purple and yellow shapes" /></main></AdminLayout>;
}
