import { globSync } from 'node:fs';
import type { CodegenConfig } from '@graphql-codegen/cli';

const config = {
  strictScalars: true,
  // ISO 8601 strings: Date 2026-12-01, LocalTime 20:00:00, DateTime 2026-12-01T20:00:00+01:00
  scalars: { UUID: 'string', Date: 'string', LocalTime: 'string', DateTime: 'string' },
  enumsAsTypes: true,
  useTypeImports: true,
  avoidOptionals: { field: true },
};

/**
 * TypeScript types from the backend's schema files (schema-first: the .graphqls files are the contract) and typed
 * documents for the operations in src/app. Output is generated, not committed: `npm run codegen` (runs before
 * start, build and test) — like generated sources in Maven.
 *
 * Every x.graphql gets its own x.generated.ts, so that a page loads only its own operations: a single file for all of
 * them would land whole in the initial bundle. A file can use only its own fragments.
 */
const codegen: CodegenConfig = {
  schema: '../backend/src/main/resources/graphql/*.graphqls',
  generates: Object.fromEntries(
    globSync('src/app/**/*.graphql').map((documents) => [
      documents.replace(/\.graphql$/, '.generated.ts'),
      { documents, plugins: ['typescript-operations', 'typed-document-node'], config },
    ]),
  ),
};

export default codegen;
