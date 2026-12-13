// Petite base « à la D1 » au-dessus du SQLite d'un Durable Object.
//
// Le code du site a été écrit pour D1 (prepare / bind / first / all / run / batch). Le compte Cloudflare ayant
// atteint sa limite de bases D1, les données vivent dans le SQLite d'un Durable Object ; cet adaptateur lui offre
// les mêmes appels, ce qui évite de réécrire chaque requête. Seul ce qu'utilise le site est fourni.

/** Résultat d'une requête : lignes lues et nombre de lignes modifiées. */
export type QueryResult<T> = { results: T[]; meta: { changes: number } };

export interface Statement {
  bind(...values: unknown[]): Statement;
  first<T>(): Promise<T | null>;
  all<T>(): Promise<QueryResult<T>>;
  run(): Promise<QueryResult<unknown>>;
}

export interface Db {
  prepare(query: string): Statement;
  /** Exécute les requêtes dans une seule transaction, dans l'ordre. */
  batch(statements: Statement[]): Promise<QueryResult<unknown>[]>;
}

/** Requête préparée : le texte SQL et ses valeurs, exécutée par `exec`. */
class SqlStatement implements Statement {
  constructor(
    private readonly sql: SqlStorage,
    readonly query: string,
    readonly values: unknown[] = [],
  ) {}

  bind(...values: unknown[]): Statement {
    return new SqlStatement(this.sql, this.query, values);
  }

  /** Exécution immédiate (le SQLite d'un Durable Object est synchrone). */
  execNow<T>(): QueryResult<T> {
    const cursor = this.sql.exec(this.query, ...(this.values as SqlStorageValue[]));
    const results = cursor.toArray() as T[];
    return { results, meta: { changes: cursor.rowsWritten } };
  }

  async first<T>(): Promise<T | null> {
    return this.execNow<T>().results[0] ?? null;
  }

  async all<T>(): Promise<QueryResult<T>> {
    return this.execNow<T>();
  }

  async run(): Promise<QueryResult<unknown>> {
    return this.execNow();
  }
}

export class SqlDb implements Db {
  constructor(
    private readonly sql: SqlStorage,
    private readonly storage: DurableObjectStorage,
  ) {}

  prepare(query: string): Statement {
    return new SqlStatement(this.sql, query);
  }

  async batch(statements: Statement[]): Promise<QueryResult<unknown>[]> {
    return this.storage.transactionSync(() => statements.map((s) => (s as SqlStatement).execNow()));
  }
}
