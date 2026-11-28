/* PROJECT: MINI-COMPILER 
 * START DATE: 11/16/2026
 *
 *
 * GOAL: Convert .txt high-level language into assembly using Java.
 *
 *
 * TODO: 
 *	1. Get input file from user [-a little progress-] 
 *
 *    	(easy: idea A): Get file-path from the terminal by calling the program directly with a command like "java Main [insert file path here]" 
 *                - PROS: Immediately passes a String array to the 'public static void main' method in ordered fragments, 
 *                - CONS: Relies on the terminal for input, retrieving exact filepaths can get tedious depending on there location
 *
 *      (medium: idea B): Get file-path from a ui-interface using a java ui library like swing.
 *                - PROS: Extremely easy to navigate for file selection.
 *                - CONS: Using an external library could introduce unknown errors/interactions,
 *                        the library could be unsupported or broken on certain operating systems.
 *
 *      (comment) Liam: I'd say implementing idea A first then if enough time is avaliable, we could make idea B an optional feature through a command argument.                        
 *
 *  2. Read file and translate it into machine-code that will be representated as a giant string. [-unfinished-] 
 *     
 *      (comment) Liam: Making a giant string could also NOT be the move here, but I'm just putting it here for now.
 *      (comment) Jared: Identify each type of text by splitting where the spaces are, giving them all a different meaning based on if it is a keyword, identifier, or delimiter. Save their location in the file by line/column
 *      (comment) Liam: We could make each token type a seperate class (KeywordToken, IdentifierToken, and DelimiterToken) and store them in a parent class (TokenizedFileContent) to organize.
 *                      Just trying to think of how each token is going to interact with one another and how location is going to be tracked between them.
 *      
 *
 *  3. Turn the string into a .s output file. 
 * 
 *      - Finished for expressions and integer vars?
 *
 *  4. Run the file. [-unfinished-]
 *
 */

import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Scanner;
import java.nio.file.Files;
import java.nio.file.Path;


public class Main {

	/** MEMBERS *********************************************************/

	// MEMORY ALLOCATION
	private static int nextOffset = 0;

	// FILE-RELATED CONSTANTS
	private static final String ACCEPTED_FILE_EXTENSION = ".txt";
	
	// ERROR MESSAGES
	private static final String ERRORMSG_NO_ARGUMENTS = "No input file path was given.";
	private static final String ERRORMSG_INVALID_PATH = "The input file's path is invalid.";
	private static final String ERRORMSG_INVALID_FILETYPE = "The input file is not a valid file type.";
	private static final String ERRORMSG_INPUT_FILE_IS_UNREADABLE = "The input file is unreadable.";
	private static final String ERRORMSG_FAILED_TO_TOKENIZE_FILE = "The input file cannot be tokenized.";

	// PATTERNS
	private static final String DELIMITING_REGEX = "\\s+|(?<=;)|(?=;)";
	private static final String VARIABLE_REGEX   = "([a-zA-Z_])[a-zA-z0-9_]*";
	private static final String INTEGER_REGEX    = "0|([-]?[1-9][0-9]*)";

	/** ENUMS ***********************************************************/

	private enum ErrorType {
		INVALID_TOKEN_TYPE
	}

	private enum DataType {
		INT,
		//FLOAT,
		BOOL
	}

	private enum KeywordType {
		INIT_INT,
		//INIT_FLOAT,
		INIT_BOOL,
		RETURN,
		//BREAK,
		IF,
		ELSE
	}

	private enum OperatorType {
		EQ,      // ==
		NEQ,     // !=
		GREATER, // >
		LESSER,  // <
		GRTEQ,   // >=
		LESEQ,   // <=
		NOT,     // ! (implementation will require this to be a seperate token so it needs to be in the delimiter pattern)
		INIT,    // =
		ADD,     // +
		SUB,     // -
		MUL,     // *
		DIV      // /
	}

	private enum PunctuationType {
		END,         // ;
		END_SCOPE,   // }
		START_SCOPE, // {
	}

	private enum ExpressionType {
		BOOL,
		INT,
		//FLOAT
	}

	/** CLASSES ********************************************************/

	// ABSTRACTS
	private static abstract class Token {
		public int lineNumber;
		public int linePos;
		public String fragment; 
		public Token(String fragment, int lineNumber, int linePos) { this.fragment = fragment; this.lineNumber = lineNumber; this.linePos = linePos; }
	}

	private static abstract class Literal extends Token {
		public Literal(String fragment, int lineNumber, int linePos) { super(fragment, lineNumber, linePos); }
	}

	// TOKENS
	private static class Keyword extends Token {
		public KeywordType keywordType;
		public Keyword(String fragment, int lineNumber, int linePos, KeywordType keywordType) { super(fragment, lineNumber, linePos); this.keywordType = keywordType; }
	}

	private static class Operator extends Token {
		public OperatorType opType;
        public Operator(String fragment, int lineNumber, int linePos, OperatorType opType) { super(fragment, lineNumber, linePos); this.opType = opType; }
	}

	private static class Punctuation extends Token {
		public PunctuationType puncType;
		public Punctuation(String fragment, int lineNumber, int linePos, PunctuationType puncType) { super(fragment, lineNumber, linePos); this.puncType = puncType; }
	}


	private static class Identifier extends Token {
		public int offset;   
		public Keyword initializer;
		public Literal value;
		public int refCount = 0;
		public Identifier(String fragment, int lineNumber, int linePos) { super(fragment, lineNumber, linePos); }
	}

	// LITERALS
	private static class BoolLiteral extends Literal {
		public boolean value;
		public BoolLiteral(String fragment, int lineNumber, int linePos, boolean value) { super(fragment, lineNumber, linePos); this.value = value; }
	}

	private static class IntLiteral extends Literal {
		public int value;
		public IntLiteral(String fragment, int lineNumber, int linePos, int value) { super(fragment, lineNumber, linePos); this.value = value; }
	}

	/*******************************************************************/

	/** DEBUGGING ******************************************************/

	private static void printTokens(ArrayList<ArrayList<Token>> tokens) {
		for (int lineNumber = 0; lineNumber<tokens.size(); ++lineNumber) {
			ArrayList<Token> line = tokens.get(lineNumber);
			System.out.print("LINE " + lineNumber + ":   ");
			for (int linePos = 0; linePos<line.size(); ++linePos) {
				System.out.print(line.get(linePos).getClass().getName() + " ");
			}
			System.out.println();
		}
	}

	/*******************************************************************/
	
	/** METHODS ********************************************************/

	//Allocating memory space for data types
	private static void allocate(Identifier id) {
		nextOffset += 4;
		id.offset = nextOffset;       
	}


	private static String valueOf(Token t) {
    	if (t instanceof IntLiteral) {
        	return t.fragment;
    	}

    	Identifier id = (Identifier) t;
    	return "DWORD PTR [rbp-" + id.offset + "]";
	}

	private static void emitExpression(ArrayList<Token> expr, StringBuilder asm) {
		// expr looks like: [5] [+] [6] [-] [x] ...
		// move first value into eax
		asm.append("    mov eax, ").append(valueOf(expr.get(0))).append("\n");

		//Loops through entire expression size going two at a time (for expression and value)
		for (int i = 1; i < expr.size(); i += 2) {
			Token current = expr.get(i);
			if (current instanceof Operator op) { // Operator can be + - or *
				String right = valueOf(expr.get(i + 1)); // Value to the right of expression

				//Uses appropriate operator expression for what the operator is
				switch (op.opType) {
					case ADD -> asm.append("    add eax, ").append(right).append("\n");
					case SUB -> asm.append("    sub eax, ").append(right).append("\n");
					case MUL -> asm.append("    imul eax, ").append(right).append("\n");
					default -> sendUniqueTokenErrorMessage(op);
				}
			} else {
				sendUniqueTokenErrorMessage(current);
			}
		}
	}

	private static void emitDeclaration(Identifier id, ArrayList<Token> expr, StringBuilder asm) {
		emitExpression(expr, asm);
		//Assigns value to the new eax after performing required operations
		asm.append("    mov DWORD PTR [rbp-").append(id.offset).append("], eax\n");
	}

	private static void iterateLines(ArrayList<ArrayList<Token>> tokens, StringBuilder asm){

		for (int i = 0; i < tokens.size(); i++) {
    		ArrayList<Token> line = tokens.get(i);
			Token first = line.get(0);

			if (first instanceof Keyword) {
				Identifier id = (Identifier) line.get(1);
				allocate(id);

				// Only emit code if there's an "= expression ;" part
				if (line.size() > 3) {
					//Creates a sub array with everything after equals sign
					ArrayList<Token> expr = new ArrayList<>(line.subList(3, line.size() - 1));
					emitDeclaration(id, expr, asm);
				}
			}
			// If the line doesnt start with a keyword but does start with an
			 else if (first instanceof Identifier) {
				Identifier id = (Identifier) first;
				
				ArrayList<Token> expr = new ArrayList<Token>();
				for (int j = 2; j < line.size() - 1; j++) {
					expr.add(line.get(j));
				}
				emitDeclaration(id, expr, asm);
			}
			
		}
	}
	
	//Writes the finalized assembly to the file path
	private static void writeAssembly(StringBuilder body, String path) throws IOException {
		String frame = String.valueOf(((nextOffset + 15) / 16) * 16);
		String out =
			".intel_syntax noprefix\n" +
			".globl main\n" +
			"main:\n" +
			"    push rbp\n" +
			"    mov rbp, rsp\n" +
			"    sub rsp, " + frame + "\n" +   //frame is how much memory is allocated
			body +
			"    mov eax, 0\n" +
			"    leave\n" +
			"    ret\n";

		Files.writeString(Path.of(path), out);
	}

	// LEXICAL ANALYSIS: Reads through a file, splits each line into fragments, and generates tokens based off them. Returns all tokens in an 2d arraylist with each row representing
	// the tokens in each line.
	private static ArrayList<ArrayList<Token>> lexicalAnalysis(File file) {

		HashMap<String, Identifier> idCache = new HashMap<String, Identifier>();
		ArrayList<ArrayList<Token>> lines = new ArrayList<ArrayList<Token>>();

		try (Scanner reader = new Scanner(file)) {
			for (int lineNumber = 0; reader.hasNextLine(); ++lineNumber) {

				// reader.nextLine() -> returns String representing line in file -> call '.split' with a regex pattern for whitespace/semicolons onto string -> returns String[]
				String[] fragments = reader.nextLine().split(DELIMITING_REGEX);
				if (fragments.length == 0) { continue; }

				ArrayList<Token> line = new ArrayList<Token>();
				lines.add(line);

				// Iterate through each fragment of the line.
				for (int linePos = 0; linePos<fragments.length; ++linePos) {

					// TODO: Finish body
					String fragment = fragments[linePos];
					// System.out.println("FRAGMENT AT " + linePos + ": " + fragment);

					Token token = null;
					switch(fragment) {
						case "+" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.ADD);
						case "-" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.SUB);
						case "*" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.MUL);
						case "/" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.DIV);
						case "!=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.NEQ);
						case ">" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.GREATER);
						case "<" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.LESSER);
						case ">=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.GRTEQ);
						case "<=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.LESEQ);
						case "=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.INIT);
						case "==" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.EQ);
						case ";"  -> token = new Punctuation(fragment, lineNumber, linePos, PunctuationType.END);
						case "{" -> token = new Punctuation(fragment, lineNumber, linePos, PunctuationType.START_SCOPE);
						case "}" -> token = new Punctuation(fragment, lineNumber, linePos, PunctuationType.END_SCOPE);
						case "int" -> token = new Keyword(fragment, lineNumber, linePos, KeywordType.INIT_INT);
						case "false" -> token = new BoolLiteral(fragment, lineNumber, linePos, false);
						case "true" -> token = new BoolLiteral(fragment, lineNumber, linePos, true);
						default -> {
							if (fragment.matches(VARIABLE_REGEX)) {
								Identifier id = idCache.get(fragment);
								if (id != null) {
									token = id;	
								} else {
									id = new Identifier(fragment, lineNumber, linePos);
									token = id;
									idCache.put(fragment, id);
								}
							} else if (fragment.matches(INTEGER_REGEX)) {
								token = new IntLiteral(fragment, lineNumber, linePos, Integer.parseInt(fragment));
							} else {
								sendErrorMessage("Error tokenizing at line " + lineNumber + " at position " + linePos + ".\nThe word '" + fragment + "' is not tokenizable.");
							}
						}
					}

					line.add(token);
				}

			}

		} catch (FileNotFoundException e) { 
			sendErrorMessage(ERRORMSG_FAILED_TO_TOKENIZE_FILE);
		}

		return lines;

	}

	// Sends a passed error message and immediately exits the JVM.
	private static void sendErrorMessage(String msg) { System.err.println(msg); System.exit(-1); }

	// Sends an error message using a token as the context.
	private static void sendUniqueTokenErrorMessage(Token token) { sendErrorMessage("FAILED TO TOKENIZE FILE: Line " + token.lineNumber + " at token " + token.linePos + " : '" + token.fragment + "'"); }
	
	// Accepts a list of strings representing command-line arguments.
	// The primary argument (first argument) would be the file-path to the 
	// input file.
	private static File getValidFileFromInputArguments(String[] args) {
		
		// ERROR CHECK: No arguments passed.
		if (args.length == 0) { sendErrorMessage(ERRORMSG_NO_ARGUMENTS); }
		
		// Make a file object from the assumed path.
		// File objects do not check if they are valid, so manual validity
		// checks are needed.
		File file = new File(args[0]);
		
		// ERROR CHECK: Does the file not exist?
		if (!file.isFile()) { sendErrorMessage(ERRORMSG_INVALID_PATH); }
		
		// ERROR CHECK: Is the file not readable?
		if (!file.canRead()) { sendErrorMessage(ERRORMSG_INPUT_FILE_IS_UNREADABLE); }
		
		// ERROR CHECK: Does the file have a readable filetype?
		String filename = file.getName();
		if (filename.length() < 3 || !filename.endsWith(ACCEPTED_FILE_EXTENSION)) { sendErrorMessage(ERRORMSG_INVALID_FILETYPE); }
		
		return file;
	}
	
	public static void main(String[] args) {

		// TRANSLATE
		ArrayList<ArrayList<Token>> tokens = lexicalAnalysis(getValidFileFromInputArguments(args));
		StringBuilder asm = new StringBuilder();
		iterateLines(tokens, asm);
		
		// OUTPUT
		try {
        	writeAssembly(asm, "out.s");
    	} catch (IOException e) {
        	sendErrorMessage("Could not write the output file.");
    	}
	}
	
	/*******************************************************************/
}
