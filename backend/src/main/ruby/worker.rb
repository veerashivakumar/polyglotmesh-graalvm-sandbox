require "json"
require "securerandom"
require "stringio"

MAX_REQUEST_BYTES = 65_536
MAX_SOURCE_CHARS = 20_000
MAX_OUTPUT_BYTES = 16_384
TRUNCATION_MARKER = "[output truncated]"

class BoundedCapture < StringIO
  def initialize
    super
    @truncated = false
  end

  def write(value)
    text = value.to_s
    return text.length if @truncated

    remaining = MAX_OUTPUT_BYTES - string.bytesize
    if text.bytesize <= remaining
      super(text)
    else
      prefix = text.byteslice(0, remaining).to_s.force_encoding(Encoding::UTF_8).scrub
      super(prefix)
      @truncated = true
    end
    text.length
  end

  def value
    captured = string
    return captured unless @truncated

    prefix_limit = MAX_OUTPUT_BYTES - TRUNCATION_MARKER.bytesize
    prefix = captured.byteslice(0, prefix_limit).to_s.force_encoding(Encoding::UTF_8).scrub
    prefix + TRUNCATION_MARKER
  end
end

request_bytes = STDIN.read(MAX_REQUEST_BYTES + 1)
exit 2 if request_bytes.nil? || request_bytes.bytesize > MAX_REQUEST_BYTES

begin
  request = JSON.parse(request_bytes)
rescue JSON::ParserError
  exit 2
end

unless request.is_a?(Hash) &&
       request["language"] == "ruby" &&
       request["code"].is_a?(String) &&
       !request["code"].strip.empty? &&
       request["code"].length <= MAX_SOURCE_CHARS
  exit 2
end

execution_id = request["executionId"]
execution_id = SecureRandom.uuid unless execution_id.is_a?(String) && !execution_id.empty?

captured_stdout = BoundedCapture.new
captured_stderr = BoundedCapture.new
original_stdout = $stdout
original_stderr = $stderr
start = Process.clock_gettime(Process::CLOCK_MONOTONIC)
status = "SUCCESS"
error = nil

begin
  $stdout = captured_stdout
  $stderr = captured_stderr
  eval(request["code"], TOPLEVEL_BINDING, "<polyglotmesh>")
rescue SyntaxError => exception
  status = "ERROR"
  error = "Ruby syntax error: #{exception.message.to_s.lines.first.to_s.strip}"
rescue Exception => exception
  status = "ERROR"
  detail = exception.message.to_s.strip
  error = "Ruby execution failed: #{exception.class}"
  error += ": #{detail}" unless detail.empty?
ensure
  $stdout = original_stdout
  $stderr = original_stderr
end

output = captured_stdout.value
stderr = captured_stderr.value
error = error.byteslice(0, 300).to_s if error
elapsed_ms = ((Process.clock_gettime(Process::CLOCK_MONOTONIC) - start) * 1_000).to_i

STDOUT.write(JSON.generate({
  executionId: execution_id,
  language: "ruby",
  status: status,
  output: output,
  error: error,
  stderr: stderr,
  executionTimeMs: elapsed_ms
}))
