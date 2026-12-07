package net.emskyblock.client.util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;

/** The one HTTP client EMSkyblock uses for its data downloads, identifying itself only as EMSkyblock. */
public final class Http {
	public static final HttpClient CLIENT = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(15))
		.build();

	private Http() {
	}

	/** A GET request with EMSkyblock's user agent and a 30 second timeout. */
	public static HttpRequest.Builder request(URI uri) {
		return HttpRequest.newBuilder(uri)
			.header("User-Agent", "EMSkyblock/" + EMSkyblockBuild.modVersion())
			.timeout(Duration.ofSeconds(30))
			.GET();
	}
}
