#ifndef LOG_H
#define LOG_H

#include "system_time_compat.h"
#include <ctime>
#include <iostream>
#include <sstream>
#include <string>

#if defined(__ANDROID__)
#include <android/log.h>
#endif

class Logger {
public:
	enum Level { SILENT = 0, ERROR = 1, INFO = 3, DEBUG = 4 };
	Level level;
	static Level log_level;

	Logger(Level _level): level(_level)
#if defined(__ANDROID__)
		, buffer()
#endif
	{}

	template<class T> Logger &operator<<(const T &msg) {
		if(level <= Logger::log_level) {
			std::cout << msg;
			writeToBuffer(msg);
		}
		return *this;
	}

	// define an operator<< to take in std::endl
	typedef std::basic_ostream<char, std::char_traits<char> > CoutType;
	typedef CoutType& (*StandardEndLine)(CoutType&);
	Logger& operator<<(StandardEndLine manip) {
		if(level <= Logger::log_level) {
			manip(std::cout);
			if(manip == static_cast<StandardEndLine>(std::endl<char, std::char_traits<char>>)) {
				appendNewline();
			} else if(manip == static_cast<StandardEndLine>(std::flush<char, std::char_traits<char>>)) {
				flushBuffer();
			}
		}
		return *this;
	}

	void flush() {
		if(level <= Logger::log_level) {
			std::cout << std::flush;
			flushBuffer();
		}
	}

private:
	static constexpr const char* kTag = "UntruncNative";

#if defined(__ANDROID__)
	std::string buffer;
#endif

	template <typename T>
	void writeToBuffer(const T& msg) {
#if defined(__ANDROID__)
		std::ostringstream oss;
		oss << msg;
		const std::string text = oss.str();
		appendText(text);
#else
		(void)msg;
#endif
	}

	void appendText(const std::string& text) {
#if defined(__ANDROID__)
		for(char c : text) {
			buffer.push_back(c);
			if(c == '\n') {
				flushBuffer();
			}
		}
#else
		(void)text;
#endif
	}

	void appendNewline() {
#if defined(__ANDROID__)
		buffer.push_back('\n');
		flushBuffer();
#endif
	}

	void flushBuffer() {
#if defined(__ANDROID__)
		if(buffer.empty())
			return;

		// Avoid logging empty newline-only strings
		if(buffer.back() == '\n')
			buffer.pop_back();
		if(buffer.empty())
			return;

		__android_log_print(levelToPriority(level), kTag, "%s", buffer.c_str());
		buffer.clear();
#endif
	}

	static int levelToPriority(Level lvl) {
#if defined(__ANDROID__)
		switch(lvl) {
			case ERROR: return ANDROID_LOG_ERROR;
			case INFO:  return ANDROID_LOG_INFO;
			case DEBUG: return ANDROID_LOG_DEBUG;
			default:    return ANDROID_LOG_VERBOSE;
		}
#else
		(void)lvl;
		return 0;
#endif
	}
};

class Log {
public:
	static Logger error;
	static Logger info;
	static Logger debug;

	static void flush() {
		error.flush();
		info.flush();
		debug.flush();
	}
};

#endif // LOG_H

