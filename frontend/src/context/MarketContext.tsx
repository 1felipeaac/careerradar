import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import type { JobMarket } from '../lib/schemas';

export type ActiveMarketFilter = 'ALL' | JobMarket;

interface MarketContextValue {
  activeMarket: ActiveMarketFilter;
  setActiveMarket: (market: ActiveMarketFilter) => void;
}

const MarketContext = createContext<MarketContextValue | null>(null);

export function MarketProvider({
  initialMarket = 'ALL',
  children,
}: {
  initialMarket?: ActiveMarketFilter;
  children: ReactNode;
}) {
  const [activeMarket, setActiveMarket] = useState<ActiveMarketFilter>(initialMarket);

  const value = useMemo<MarketContextValue>(
    () => ({ activeMarket, setActiveMarket }),
    [activeMarket],
  );

  return <MarketContext.Provider value={value}>{children}</MarketContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useActiveMarket(): MarketContextValue {
  const ctx = useContext(MarketContext);
  if (!ctx) {
    throw new Error('useActiveMarket deve ser utilizado dentro de MarketProvider');
  }
  return ctx;
}
