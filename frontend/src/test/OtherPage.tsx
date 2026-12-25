import { useLocation } from 'react-router-dom';

/** Stands in for the pages a test does not render, so it can check where the user ended up. */
export default function OtherPage() {
  const { pathname, search } = useLocation();
  return <p>Opened {pathname + search}</p>;
}
