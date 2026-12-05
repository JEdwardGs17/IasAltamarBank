export interface OwnAccount {
  number: string;
  alias: string;
}

export interface ClientSession {
  clientId: string;
  accounts: OwnAccount[];
}
