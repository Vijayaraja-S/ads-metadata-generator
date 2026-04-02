package com.p3.ads.beans.input;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionDetails {
  private String username;
  private String password;
  @Builder.Default private String host = "localhost";
  private String database;
  @Builder.Default private String schema = "archon";
  @Builder.Default private int port = 5432;
}
