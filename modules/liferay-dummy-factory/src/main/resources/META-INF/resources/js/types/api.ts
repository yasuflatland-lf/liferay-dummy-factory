export interface PerSiteResult {
	groupId: number;
	siteName: string;
	created: number;
	failed: number;
	error?: string;
}

export interface MultiSiteResult {
	ok: boolean;
	totalRequested: number;
	totalCreated: number;
	perSite: PerSiteResult[];
}

export type ApiResponse<T = unknown> =
	| {success: true; data: T}
	| {success: false; data?: T; error: string};
