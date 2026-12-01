import '@testing-library/jest-dom/vitest';
import { vi } from "vitest";

vi.mock("../app/services/csrf-token", () => ({
  getCsrfHeaders: async () => new Headers({ "X-XSRF-TOKEN": "csrf-test-token" }),
}));
