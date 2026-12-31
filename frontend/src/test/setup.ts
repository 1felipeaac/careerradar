import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { server } from './mocks/server';
import { resetMockStore } from './mocks/handlers';

// Polyfill ResizeObserver for Recharts ResponsiveContainer in jsdom
class ResizeObserverStub {
  observe() {
    // no-op
  }
  unobserve() {
    // no-op
  }
  disconnect() {
    // no-op
  }
}

if (typeof window !== 'undefined') {
  if (!('ResizeObserver' in window)) {
    Object.defineProperty(window, 'ResizeObserver', {
      writable: true,
      configurable: true,
      value: ResizeObserverStub,
    });
  }

  // Polyfill native <dialog> showModal / close methods for jsdom
  if (typeof HTMLDialogElement !== 'undefined') {
    const dialogProto = HTMLDialogElement.prototype as Partial<HTMLDialogElement>;
    if (typeof dialogProto.showModal !== 'function') {
      HTMLDialogElement.prototype.showModal = function showModal() {
        this.setAttribute('open', '');
      };
    }
    if (typeof dialogProto.close !== 'function') {
      HTMLDialogElement.prototype.close = function close() {
        this.removeAttribute('open');
        this.dispatchEvent(new Event('close'));
      };
    }
  }
}

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => {
  cleanup();
  server.resetHandlers();
  resetMockStore();
});
afterAll(() => server.close());
