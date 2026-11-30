import { Link } from 'react-router-dom';
import Icon from './Icon.jsx';

/** TabBar - floating Liquid-Glass bottom navigation (max 5 items). */
const TabBar = ({ items, pathname }) => (
  <nav className="tabbar">
    {items.map((item) => (
      <Link
        key={item.path}
        to={item.path}
        className={`tab ${pathname === item.path || (item.path !== '/' && pathname.startsWith(`${item.path}/`)) ? 'active' : ''}`.trim()}
        aria-current={pathname === item.path || (item.path !== '/' && pathname.startsWith(`${item.path}/`)) ? 'page' : undefined}
        data-tour={`nav-${item.path}`}
      >
        <span className="ti">
          <Icon name={item.icon} size={21} />
        </span>
        <span className="tab-label">{item.label}</span>
      </Link>
    ))}
  </nav>
);

export default TabBar;
